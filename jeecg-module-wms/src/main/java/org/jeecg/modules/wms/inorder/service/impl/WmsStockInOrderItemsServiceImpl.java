package org.jeecg.modules.wms.inorder.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.jeecg.modules.wms.config.WarehouseDictEnum;
import org.jeecg.modules.wms.inorder.entity.WmsStockInOrderItems;
import org.jeecg.modules.wms.inorder.mapper.WmsStockInOrderItemsMapper;
import org.jeecg.modules.wms.inorder.service.IWmsStockInOrderItemsService;
import org.jeecg.modules.wms.wmstasks.entity.WmsTasksRecords;
import org.jeecg.modules.wms.wmstasks.service.IWmsTasksRecordsService;
import org.springframework.stereotype.Service;
import java.util.List;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * @Description: 入库单明细
 * @Author: jeecg-boot
 * @Date:   2026-09-28
 * @Version: V1.0
 */
@Service
public class WmsStockInOrderItemsServiceImpl extends ServiceImpl<WmsStockInOrderItemsMapper, WmsStockInOrderItems> implements IWmsStockInOrderItemsService {
	
	@Autowired
	private WmsStockInOrderItemsMapper wmsStockInOrderItemsMapper;
	
	@Override
	public List<WmsStockInOrderItems> selectByMainId(String mainId) {
		return wmsStockInOrderItemsMapper.selectByMainId(mainId);
	}
    @Autowired
    private IWmsTasksRecordsService wmsTasksRecordsService;

    @Override
    public void updateReceivedStatus(String stockInOrderItemId) {
        // 1. 查明细，查询该明细所有的收货记录
        WmsStockInOrderItems stockInOrderItems = this.getById(stockInOrderItemId);
        List<WmsTasksRecords> records  = wmsTasksRecordsService.list(new LambdaQueryWrapper<>(WmsTasksRecords.class)
                .eq(WmsTasksRecords::getStockInOrderItemId, stockInOrderItemId));

        // 2.根据收货记录，汇总良品、不良品的总数量
        int badQuantity  = records.stream().filter(record -> record.getInventoryAttribute().equals(WarehouseDictEnum.INVENTORY_ATTRIBUTE_DEFECTIVE.getCode()))
                .mapToInt(WmsTasksRecords::getExecQuantity).sum();

        // 汇总良品数量
        int goodQuantity  = records.stream().filter(record -> record.getInventoryAttribute().equals(WarehouseDictEnum.INVENTORY_ATTRIBUTE_GOOD.getCode()))
                .mapToInt(WmsTasksRecords::getExecQuantity).sum();

        // 3.更新明细数量，如果收完，把状态改成收货完成
        stockInOrderItems.setReceivedQuantity(goodQuantity);
        stockInOrderItems.setDefectiveQuantity(badQuantity);
        if(stockInOrderItems.getExpectedQuantity().equals(goodQuantity + badQuantity)){
            stockInOrderItems.setStatus(WarehouseDictEnum.INBOUND_DETAIL_RECEIVED.getCode());
        }
        this.updateById(stockInOrderItems);

    }
}
