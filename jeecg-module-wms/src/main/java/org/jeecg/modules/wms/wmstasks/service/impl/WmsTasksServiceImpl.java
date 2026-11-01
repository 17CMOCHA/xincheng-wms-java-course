package org.jeecg.modules.wms.wmstasks.service.impl;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.jeecg.common.exception.JeecgBootException;
import org.jeecg.common.util.DateUtils;
import org.jeecg.common.util.RedisUtil;
import org.jeecg.modules.wms.config.WarehouseDictEnum;
import org.jeecg.modules.wms.inorder.entity.WmsStockInOrderItems;
import org.jeecg.modules.wms.inorder.entity.WmsStockInOrders;
import org.jeecg.modules.wms.inorder.service.IWmsStockInOrderItemsService;
import org.jeecg.modules.wms.inorder.service.IWmsStockInOrdersService;
import org.jeecg.modules.wms.wmstasks.entity.WmsTasks;
import org.jeecg.modules.wms.wmstasks.mapper.WmsTasksMapper;
import org.jeecg.modules.wms.wmstasks.service.IWmsTasksService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * @Description: 任务表
 * @Author: jeecg-boot
 * @Date:   2026-10-26
 * @Version: V1.0
 */
@Service
public class WmsTasksServiceImpl extends ServiceImpl<WmsTasksMapper, WmsTasks> implements IWmsTasksService {

    @Autowired
    private IWmsStockInOrdersService stockInOrdersService; // 入库单Service
    @Autowired
    private IWmsStockInOrderItemsService stockInOrderItemsService; // 入库单明细Service
    @Autowired
    private RedisUtil redisUtil; // 生成唯一任务号

    @Override
    @Transactional(rollbackFor = Exception.class) // 事务保证：任务创建+状态更新原子性
    public void createReceiveTask(String inOrderId, String operator) {
        // 1. 校验入库单合法性（状态必须是审核通过）
        WmsStockInOrders stockInOrders = stockInOrdersService.getById(inOrderId);
        if (stockInOrders == null) {
            throw new JeecgBootException("入库单不存在");
        }
        // 核心校验：只有审核通过的入库单才能创建收货任务
        if (!WarehouseDictEnum.INBOUND_APPROVED.getCode().equals(stockInOrders.getStatus())) {
            throw new JeecgBootException("仅审核通过的入库单可创建收货任务");
        }

        // 2. 查询入库单明细（1明细→1任务）
        List<WmsStockInOrderItems> itemList = stockInOrderItemsService.selectByMainId(inOrderId);
        if (itemList.isEmpty()) {
            throw new JeecgBootException("入库单无明细，无法创建收货任务");
        }

        // 3. 批量创建收货任务（循环明细，逐个生成任务）
        List<WmsTasks> taskList = new ArrayList<>();
        for (WmsStockInOrderItems item : itemList) {
            WmsTasks task = new WmsTasks();
            // 3.1 任务基础信息
            task.setTaskNumber(generateTaskCode()); // 生成唯一任务号
            task.setTaskType(WarehouseDictEnum.TASK_TYPE_RECEIVING.getCode()); // 任务类型：收货
            task.setTaskStatus(WarehouseDictEnum.TASK_STATUS_CREATED.getCode()); // 初始状态：已创建
            task.setCreateTime(new Date()); // 创建时间

            // 3.2 关联关系字段（核心！绑定入库单、明细、商品）
            task.setStockInOrderId(inOrderId); // 关联入库单
            task.setStockInOrderItemId(item.getId()); // 关联明细
            task.setProductId(item.getProductId()); // 关联商品
            task.setTargetWarehouseId(stockInOrders.getWarehouseId()); // 关联仓库

            // 3.3 数量相关（来自入库单明细）
            task.setQuantity(item.getExpectedQuantity()); // 计划收货数量
            task.setCompletedQuantity(0); // 初始已完成数量：0

            // 3.4 执行人
            task.setOperator(operator); // 指定谁来收货

            taskList.add(task);
        }

        // 4. 批量保存任务（效率高于逐个保存）
        boolean saveSuccess = this.saveBatch(taskList);
        if (!saveSuccess) {
            throw new JeecgBootException("收货任务创建失败");
        }

        // 5. 更新入库单及明细状态为"收货中"（同步进度）
        // 5.1 更新入库单状态
        WmsStockInOrders updateOrder = new WmsStockInOrders();
        updateOrder.setId(inOrderId);
        updateOrder.setStatus(WarehouseDictEnum.INBOUND_RECEIVING.getCode());
        stockInOrdersService.updateById(updateOrder);

        // 5.2 更新入库单明细状态（所有明细统一改为"收货中"）
        boolean updateItemSuccess = stockInOrderItemsService.update(
                null,
                new LambdaUpdateWrapper<WmsStockInOrderItems>()
                        .eq(WmsStockInOrderItems::getOrderId, inOrderId)
                        .set(WmsStockInOrderItems::getStatus, WarehouseDictEnum.INBOUND_DETAIL_RECEIVING.getCode())
        );
        if (!updateItemSuccess) {
            throw new JeecgBootException("入库单明细状态更新失败，任务创建回滚");
        }
    }

    /**
     * 生成唯一任务号：TSK + 8位年月日 + 5位自增序号
     */
    private String generateTaskCode() {
        // 1. 获取8位年月日（如20251205）
        String dateStr = DateUtils.now().substring(0, 10).replace("-", "");
        // 2. Redis自增序号（保证当天唯一，避免并发重复）
        String redisKey = "wms:task:code:" + dateStr;
        long seq = redisUtil.incr(redisKey, 1);
        // 3. 设置Redis过期时间（24小时+10秒，避免内存溢出）
        if (seq == 1) {
            redisUtil.expire(redisKey, 24 * 60 * 60 + 10);
        }
        // 4. 序号补零为5位（如1→00001）
        String seqStr = String.format("%05d", seq);
        // 5. 拼接任务号（如TSK2025120500001）
        return "TSK" + dateStr + seqStr;
    }
}
