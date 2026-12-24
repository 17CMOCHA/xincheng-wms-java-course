package org.jeecg.modules.wms.wmstasks.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.PageDTO;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.github.pagehelper.Page;
import com.github.pagehelper.PageHelper;
import org.jeecg.common.exception.JeecgBootException;
import org.jeecg.common.util.DateUtils;
import org.jeecg.common.util.RedisUtil;
import org.jeecg.modules.wms.config.WarehouseDictEnum;
import org.jeecg.modules.wms.inorder.entity.WmsStockInOrderItems;
import org.jeecg.modules.wms.inorder.entity.WmsStockInOrders;
import org.jeecg.modules.wms.inorder.service.IWmsStockInOrderItemsService;
import org.jeecg.modules.wms.inorder.service.IWmsStockInOrdersService;
import org.jeecg.modules.wms.inventory.service.IWmsInventoryTransService;
import org.jeecg.modules.wms.inventory.service.impl.WmsInventoryTransByReceiving;
import org.jeecg.modules.wms.inventory.service.impl.WmsInventoryTransByPutway;
import org.jeecg.modules.wms.inventory.vo.WmsInventoryTransParam;
import org.jeecg.modules.wms.warehouse.entity.WmsStorageLocations;
import org.jeecg.modules.wms.warehouse.service.IWmsStorageLocationsService;
import org.jeecg.modules.wms.wmstasks.entity.WmsTasks;
import org.jeecg.modules.wms.wmstasks.entity.WmsTasksRecords;
import org.jeecg.modules.wms.wmstasks.mapper.WmsTasksMapper;
import org.jeecg.modules.wms.wmstasks.service.IWmsTasksRecordsService;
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
    private RedisUtil redisUtil;
    @Autowired
    private IWmsTasksRecordsService wmsTasksRecordsService;
    @Autowired
    private IWmsStorageLocationsService wmsStorageLocationsService;
    // 收货场景的库存变更实现（后续还有上架实现，这里按具体类注入，避免接口多实现冲突）
    @Autowired
    private WmsInventoryTransByReceiving wmsInventoryTransByReceiving;
    // 上架场景的库存变更实现：库存从暂存位挪到目标储位
    @Autowired
    private WmsInventoryTransByPutway wmsInventoryTransByPutway;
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
    @Transactional(rollbackFor = Exception.class)
    public void receive(WmsTasksRecords wmsTasksRecords) {
        // 步骤1：执行收货任务（记录+更新任务）
        WmsTasks wmsTasks = execute(wmsTasksRecords);
        // 步骤2：更新入库单明细的数量和状态
        stockInOrderItemsService.updateReceivedStatus(wmsTasks.getStockInOrderItemId());
        // 步骤3：更新入库单的数量和状态
        String inOrderStatus = stockInOrdersService.updateReceivedStatus(wmsTasks.getStockInOrderId());
        // 步骤4：todo 更新库存
        // 步骤4：同步库存（数量写进库存表，同时留一条库存变更记录）
        // 说明：这里存的是“收货暂存位”的库存，等上架完成再转移到正式储位
        WmsInventoryTransParam inventoryTransParam = new WmsInventoryTransParam();
        inventoryTransParam.setProductId(wmsTasks.getProductId());
        inventoryTransParam.setExecQuantity(wmsTasksRecords.getExecQuantity());
        inventoryTransParam.setWarehouseId(wmsTasks.getTargetWarehouseId());
        inventoryTransParam.setTargetLocationCode(wmsTasksRecords.getTargetLocationCode());
        inventoryTransParam.setBatchNumber(wmsTasksRecords.getBatchNumber());
        //保质期到期日
        inventoryTransParam.setExpiryDate(wmsTasksRecords.getExpiryDate());
        inventoryTransParam.setTransactionType(WarehouseDictEnum.INVENTORY_RECEIVING.getCode());
        //入库时间
        inventoryTransParam.setOperationTime(wmsTasksRecords.getOperationTime());
        inventoryTransParam.setOperator(wmsTasks.getOperator());
        // 备注只传入库单号，trans 内部会拼成“收货,向库存新增记录,入库单:xxx”
        inventoryTransParam.setRemarks(wmsTasks.getStockInOrderId());
        // 良品→可售（1）；不良品→不可售（0）
        inventoryTransParam.setIsSellable(WarehouseDictEnum.INVENTORY_ATTRIBUTE_GOOD.getCode()
                .equals(wmsTasksRecords.getInventoryAttribute()) ? "1" : "0");
        wmsInventoryTransByReceiving.transfer(inventoryTransParam);

        // 步骤5：若入库单收完，创建上架任务
        if(WarehouseDictEnum.INBOUND_RECEIVED.getCode().equals(inOrderStatus)){
            createPutawayTask(wmsTasksRecords.getStockInOrderId());
        }
    }
    /**
     * 创建上架任务
     * @param
     */
    private void createPutawayTask(String orderId) {
        // 1. 校验入库单状态：仅收货完成的入库单能创建上架任务
        WmsStockInOrders stockInOrders = stockInOrdersService.getById(orderId);
        if(!stockInOrders.getStatus().equals(WarehouseDictEnum.INBOUND_RECEIVED.getCode())){
            return;
        }

        // 2. 查询该入库单的所有收货记录
        WmsTasksRecords query = new WmsTasksRecords();
        query.setStockInOrderId(orderId);
        List<WmsTasksRecords> list = wmsTasksRecordsService.list(new LambdaQueryWrapper<>(WmsTasksRecords.class)
                .eq(WmsTasksRecords::getStockInOrderId, orderId));

        for (WmsTasksRecords receiveRecord : list) {
            // 过滤不良品：不良品无需上架（通常存放在不良品区）
            if(!WarehouseDictEnum.INVENTORY_ATTRIBUTE_GOOD.getCode().equals(receiveRecord.getInventoryAttribute())){
                continue;
            }

            // 4. 为每条良品收货记录创建1条上架任务
            WmsTasks putawayTask = new WmsTasks();
            putawayTask.setTaskNumber(generateTaskCode());//任务编号
            putawayTask.setTaskType(WarehouseDictEnum.TASK_TYPE_PUTAWAY.getCode());//上架任务
            putawayTask.setTaskStatus(WarehouseDictEnum.TASK_STATUS_CREATED.getCode());//已创建
            putawayTask.setCreateTime(new Date());
            putawayTask.setStockInOrderId(receiveRecord.getStockInOrderId());
            putawayTask.setStockInOrderItemId(receiveRecord.getStockInOrderItemId());
            putawayTask.setProductId(receiveRecord.getProductId());
            putawayTask.setQuantity(receiveRecord.getExecQuantity());//待上架数量为收货完成数量
            putawayTask.setCompletedQuantity(0);
            putawayTask.setSourceLocationCode(receiveRecord.getTargetLocationCode());//来源储位编码为收货目标储位编码
            putawayTask.setSourceContainerCode(receiveRecord.getTargetContainerCode());//来源容器编码为收货目标容器编码
            putawayTask.setTargetWarehouseId(receiveRecord.getTargetWarehouseId());
            putawayTask.setBatchNumber(receiveRecord.getBatchNumber()); //批次号
            putawayTask.setExpiryDate(receiveRecord.getExpiryDate());//保质期
            putawayTask.setOperator(receiveRecord.getOperator()); //执行人
            //执行人
            putawayTask.setOperator(receiveRecord.getOperator());
            save(putawayTask); // 插入任务表
        }
    }

    @Transactional(rollbackFor = Exception.class)
    protected WmsTasks execute(WmsTasksRecords wmsTasksRecords) {
        //约束1：总执行数量（已经执行的数量 + 本次要执行的数量）不能大于预期计划数
        // 任务对象
        String taskId = wmsTasksRecords.getTaskId();
        WmsTasks wmsTasks = this.getById(taskId);
        if (wmsTasks == null) {
            throw new JeecgBootException("任务不存在：" + taskId);
        }

        // 本次要执行的数量
        Integer execQuantity = wmsTasksRecords.getExecQuantity();
        if (execQuantity == null || execQuantity <= 0) {
            throw new JeecgBootException("执行数量必须大于0");
        }
        // 预期收货数量
        Integer expectedQuantity = wmsTasks.getQuantity();
        // 已经执行的数量
        Integer completedQuantity = wmsTasks.getCompletedQuantity() == null ? 0 : wmsTasks.getCompletedQuantity();
        // 已经执行的数量 + 本次要执行的数量 不能大于计划数量
        if (completedQuantity + execQuantity > expectedQuantity) {
            throw new JeecgBootException("总执行数量不能大于计划数量");
        }

        //约束2：不良品不能放在可售储位
        // 获取前端传递的库存属性(良品还是不良品)
        String inventoryAttribute = wmsTasksRecords.getInventoryAttribute();
        // 获取前端传递的储位编码
        String locationCode = wmsTasksRecords.getTargetLocationCode();
        // 根据储位编码查询对应的储位记录（对象包含了是否可售）
        // select * from wms_storage_locations where location_code = #{locationCode}
        LambdaQueryWrapper<WmsStorageLocations> lambdaQueryWrapper = new LambdaQueryWrapper<WmsStorageLocations>()
                .eq(WmsStorageLocations::getLocationCode, locationCode);
        WmsStorageLocations wmsStorageLocations = wmsStorageLocationsService.getOne(lambdaQueryWrapper);
        if (wmsStorageLocations == null) {
            throw new JeecgBootException("目的储位不存在：" + locationCode);
        }
        // 当前储位是否可售 1可售 0不可售
        String isSellable = wmsStorageLocations.getIsSellable();
        if ("1".equals(isSellable) && WarehouseDictEnum.INVENTORY_ATTRIBUTE_DEFECTIVE.getCode().equals(inventoryAttribute)) {
            throw new JeecgBootException("不能将不良品存放在可售储位");
        }

        //1.添加任务执行记录
        //拷贝执行任务的信息到任务记录对象、商品id,任务号,任务类型
        //仓库id
        wmsTasksRecords.setTargetWarehouseId(wmsTasks.getTargetWarehouseId());
        //入库单id
        wmsTasksRecords.setStockInOrderId(wmsTasks.getStockInOrderId());
        //入库单明细id
        wmsTasksRecords.setStockInOrderItemId(wmsTasks.getStockInOrderItemId());
        //波次id 用于波次管理
        wmsTasksRecords.setWaveOrderId(wmsTasks.getWaveOrderId());
        //波次拣货明细id 用于波次管理
        wmsTasksRecords.setWaveSkuSummaryId(wmsTasks.getWaveSkuSummaryId());
        //任务id
        wmsTasksRecords.setTaskId(wmsTasks.getId());
        //商品 id
        wmsTasksRecords.setProductId(wmsTasks.getProductId());
        //任务编码
        wmsTasksRecords.setTaskNumber(wmsTasks.getTaskNumber());
        //任务类型
        wmsTasksRecords.setTaskType(wmsTasks.getTaskType());
        //执行时间
        wmsTasksRecords.setOperationTime(new Date());
        //执行人
        wmsTasksRecords.setOperator(wmsTasks.getOperator());
        boolean save = wmsTasksRecordsService.save(wmsTasksRecords);
        if (!save) {
            throw new JeecgBootException("添加任务执行记录失败");
        }

        //2.在任务表增加完成收货数量
        boolean update = update(new LambdaUpdateWrapper<WmsTasks>()
                .eq(WmsTasks::getId, taskId)
                .setSql("completed_quantity = completed_quantity + " + execQuantity));
        if (!update) {
            throw new JeecgBootException("更新任务完成数量失败");
        }

        //3.更新任务状态，如果完成数量等于计划数量则任务状态更新为完成
        WmsTasks taskDb = getById(taskId);
        if (taskDb.getCompletedQuantity().equals(taskDb.getQuantity())) {
            update(new LambdaUpdateWrapper<WmsTasks>()
                    .eq(WmsTasks::getId, taskId)
                    .set(WmsTasks::getTaskStatus, WarehouseDictEnum.TASK_STATUS_COMPLETED.getCode())
                    .set(WmsTasks::getCompletedAt, new Date()));
        }

        return taskDb;
    }

    @Override
    public IPage<WmsTasks> list(WmsTasks wmsTasks, Integer pageNo, Integer pageSize) {
        // 分页交给 PageHelper，查询语句里已经关联好商品、货主、仓库和入库单号
        Page<WmsTasks> page = PageHelper.startPage(pageNo, pageSize);
        List<WmsTasks> list = baseMapper.queryTaskList(wmsTasks);
        PageDTO<WmsTasks> pageDTO = new PageDTO<>();
        pageDTO.setRecords(list);
        pageDTO.setTotal(page.getTotal());
        pageDTO.setSize(page.getPageSize());
        pageDTO.setCurrent(page.getPageNum());
        pageDTO.setPages(page.getPages());
        return pageDTO;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void putaway(WmsTasksRecords wmsTasksRecords) {
        // -------------------------- 第一步：任务校验 --------------------------
        String taskId = wmsTasksRecords.getTaskId();
        WmsTasks wmsTasks = this.getById(taskId);
        if (wmsTasks == null) {
            throw new JeecgBootException("任务不存在：" + taskId);
        }
        if (!WarehouseDictEnum.TASK_TYPE_PUTAWAY.getCode().equals(wmsTasks.getTaskType())) {
            throw new JeecgBootException("该任务不是上架任务，不能做上架操作");
        }
        if (WarehouseDictEnum.TASK_STATUS_COMPLETED.getCode().equals(wmsTasks.getTaskStatus())) {
            throw new JeecgBootException("任务已完成，不能重复上架");
        }

        // 本次上架数量
        Integer execQuantity = wmsTasksRecords.getExecQuantity();
        if (execQuantity == null || execQuantity <= 0) {
            throw new JeecgBootException("上架数量必须大于0");
        }
        // 已经上架的数量 + 本次数量 不能超过待上架数量
        Integer completedQuantity = wmsTasks.getCompletedQuantity() == null ? 0 : wmsTasks.getCompletedQuantity();
        if (completedQuantity + execQuantity > wmsTasks.getQuantity()) {
            throw new JeecgBootException("总执行数量不能大于计划数量");
        }

        // -------------------------- 第二步：目标储位校验 --------------------------
        String targetLocationCode = wmsTasksRecords.getTargetLocationCode();
        if (targetLocationCode == null || targetLocationCode.isEmpty()) {
            throw new JeecgBootException("目的储位不能为空");
        }
        WmsStorageLocations targetLocation = wmsStorageLocationsService.getOne(
                new LambdaQueryWrapper<WmsStorageLocations>().eq(WmsStorageLocations::getLocationCode, targetLocationCode)
        );
        if (targetLocation == null) {
            throw new JeecgBootException("目的储位不存在：" + targetLocationCode);
        }
        // 不良品不能放在可售储位
        if ("1".equals(targetLocation.getIsSellable())
                && WarehouseDictEnum.INVENTORY_ATTRIBUTE_DEFECTIVE.getCode().equals(wmsTasksRecords.getInventoryAttribute())) {
            throw new JeecgBootException("不能将不良品存放在可售储位");
        }

        // -------------------------- 第三步：库存转移（暂存位 → 目标储位） --------------------------
        WmsInventoryTransParam inventoryTransParam = new WmsInventoryTransParam();
        inventoryTransParam.setProductId(wmsTasks.getProductId());
        inventoryTransParam.setExecQuantity(execQuantity);
        inventoryTransParam.setWarehouseId(wmsTasks.getTargetWarehouseId());
        // 来源储位就是收货时放的那个暂存位
        inventoryTransParam.setSourceLocationCode(wmsTasks.getSourceLocationCode());
        inventoryTransParam.setTargetLocationCode(targetLocationCode);
        inventoryTransParam.setBatchNumber(wmsTasks.getBatchNumber());
        inventoryTransParam.setExpiryDate(wmsTasks.getExpiryDate());
        inventoryTransParam.setTransactionType(WarehouseDictEnum.INVENTORY_PUTAWAY.getCode());
        inventoryTransParam.setOperationTime(new Date());
        inventoryTransParam.setOperator(wmsTasks.getOperator());
        // 备注只传入库单id，转移说明由 ByPutway 内部拼
        inventoryTransParam.setRemarks(wmsTasks.getStockInOrderId());
        inventoryTransParam.setIsSellable(targetLocation.getIsSellable());
        wmsInventoryTransByPutway.transfer(inventoryTransParam);

        // -------------------------- 第四步：添加上架记录 --------------------------
        wmsTasksRecords.setTaskId(taskId);
        wmsTasksRecords.setTaskNumber(wmsTasks.getTaskNumber());
        wmsTasksRecords.setTaskType(wmsTasks.getTaskType());
        wmsTasksRecords.setProductId(wmsTasks.getProductId());
        // 来源储位以任务上的为准，前端传的不一定可靠
        wmsTasksRecords.setSourceLocationCode(wmsTasks.getSourceLocationCode());
        wmsTasksRecords.setTargetWarehouseId(wmsTasks.getTargetWarehouseId());
        wmsTasksRecords.setStockInOrderId(wmsTasks.getStockInOrderId());
        wmsTasksRecords.setStockInOrderItemId(wmsTasks.getStockInOrderItemId());
        wmsTasksRecords.setBatchNumber(wmsTasks.getBatchNumber());
        wmsTasksRecords.setExpiryDate(wmsTasks.getExpiryDate());
        wmsTasksRecords.setOperator(wmsTasks.getOperator());
        wmsTasksRecords.setOperationTime(new Date());
        // 上架只处理良品
        wmsTasksRecords.setInventoryAttribute(WarehouseDictEnum.INVENTORY_ATTRIBUTE_GOOD.getCode());
        boolean save = wmsTasksRecordsService.save(wmsTasksRecords);
        if (!save) {
            throw new JeecgBootException("添加上架记录失败");
        }

        // -------------------------- 第五步：累加任务完成数量 --------------------------
        boolean update = update(new LambdaUpdateWrapper<WmsTasks>()
                .eq(WmsTasks::getId, taskId)
                .setSql("completed_quantity = completed_quantity + " + execQuantity));
        if (!update) {
            throw new JeecgBootException("更新任务完成数量失败");
        }
        // 上架数量够了，任务状态置为完成
        WmsTasks taskDb = getById(taskId);
        if (taskDb.getCompletedQuantity().equals(taskDb.getQuantity())) {
            update(new LambdaUpdateWrapper<WmsTasks>()
                    .eq(WmsTasks::getId, taskId)
                    .set(WmsTasks::getTaskStatus, WarehouseDictEnum.TASK_STATUS_COMPLETED.getCode())
                    .set(WmsTasks::getCompletedAt, new Date()));
        }

        // -------------------------- 第六步：往上更新明细和入库单状态 --------------------------
        stockInOrderItemsService.updatePutawayStatus(wmsTasks.getStockInOrderItemId());
        stockInOrdersService.updatePutawayStatus(wmsTasks.getStockInOrderId());
    }
}
