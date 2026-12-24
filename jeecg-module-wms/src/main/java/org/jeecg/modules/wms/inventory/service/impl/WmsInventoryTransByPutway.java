package org.jeecg.modules.wms.inventory.service.impl;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.StringUtils;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.jeecg.common.exception.JeecgBootException;
import org.jeecg.modules.wms.inventory.entity.WmsInventory;
import org.jeecg.modules.wms.inventory.entity.WmsInventoryTrans;
import org.jeecg.modules.wms.inventory.mapper.WmsInventoryTransMapper;
import org.jeecg.modules.wms.inventory.service.IWmsInventoryService;
import org.jeecg.modules.wms.inventory.service.IWmsInventoryTransService;
import org.jeecg.modules.wms.inventory.vo.WmsInventoryTransParam;
import org.jeecg.modules.wms.products.entity.WmsProducts;
import org.jeecg.modules.wms.products.service.IWmsProductsService;
import org.jeecg.modules.wms.warehouse.entity.WmsStorageLocations;
import org.jeecg.modules.wms.warehouse.service.IWmsStorageLocationsService;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Date;

/**
 * 上架场景的库存变更：库存从暂存位挪到目标储位
 */
@Service
public class WmsInventoryTransByPutway extends ServiceImpl<WmsInventoryTransMapper, WmsInventoryTrans> implements IWmsInventoryTransService {

    @Autowired
    private IWmsProductsService wmsProductsService;

    @Autowired
    private IWmsStorageLocationsService wmsStorageLocationsService;

    @Autowired
    private IWmsInventoryService wmsInventoryService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void transfer(WmsInventoryTransParam inventoryTransParam) {
        // -------------------------- 第一步：参数合法性校验 --------------------------
        if (StringUtils.isEmpty(inventoryTransParam.getSourceLocationCode())
                || StringUtils.isEmpty(inventoryTransParam.getTargetLocationCode())
                || StringUtils.isEmpty(inventoryTransParam.getProductId())
                || inventoryTransParam.getExecQuantity() == null) {
            throw new JeecgBootException("来源储位、目标储位、商品id、执行数量不能为空");
        }
        int execQuantity = inventoryTransParam.getExecQuantity();
        if (execQuantity <= 0) {
            throw new JeecgBootException("执行数量必须大于0");
        }

        WmsProducts product = wmsProductsService.getById(inventoryTransParam.getProductId());
        if (product == null) {
            throw new JeecgBootException("商品ID[" + inventoryTransParam.getProductId() + "]不存在");
        }
        WmsStorageLocations targetLocation = wmsStorageLocationsService.getOne(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<WmsStorageLocations>()
                        .eq(WmsStorageLocations::getLocationCode, inventoryTransParam.getTargetLocationCode())
        );
        if (targetLocation == null) {
            throw new JeecgBootException("储位编码[" + inventoryTransParam.getTargetLocationCode() + "]不存在");
        }
        // 库存是否可售跟着目标储位走
        String isSellable = targetLocation.getIsSellable();

        String sourceLocationCode = inventoryTransParam.getSourceLocationCode();
        String targetLocationCode = inventoryTransParam.getTargetLocationCode();

        // -------------------------- 第二步：源储位扣减 --------------------------
        // 来源和目的相同就没必要挪动库存，只留下变更记录
        if (!sourceLocationCode.equals(targetLocationCode)) {
            WmsInventory sourceInventory = wmsInventoryService.getInventoryByUniqueKey(
                    inventoryTransParam.getProductId(), sourceLocationCode, inventoryTransParam.getBatchNumber()
            );
            if (sourceInventory == null) {
                throw new JeecgBootException("暂存位[" + sourceLocationCode + "]没有该商品的库存，无法上架");
            }
            int sourceStock = sourceInventory.getStockQuantity() == null ? 0 : sourceInventory.getStockQuantity();
            if (sourceStock < execQuantity) {
                throw new JeecgBootException("暂存位[" + sourceLocationCode + "]库存不足，当前只有" + sourceStock + "件");
            }

            if (sourceStock == execQuantity) {
                // 该批次全部上架，这条库存记录就没用了
                wmsInventoryService.removeById(sourceInventory.getId());
            } else {
                // 可用数量用 GREATEST 兜住，避免出现负数
                wmsInventoryService.update(new LambdaUpdateWrapper<WmsInventory>()
                        .eq(WmsInventory::getId, sourceInventory.getId())
                        .setSql("stock_quantity = stock_quantity - " + execQuantity)
                        .setSql("available_quantity = GREATEST(available_quantity - " + execQuantity + ", 0)"));
            }
        }

        // -------------------------- 第三步：目标储位累加 --------------------------
        inventoryTransParam.setIsSellable(isSellable);
        WmsInventory targetInventory = wmsInventoryService.getInventoryByUniqueKey(
                inventoryTransParam.getProductId(), targetLocationCode, inventoryTransParam.getBatchNumber()
        );
        if (targetInventory == null) {
            WmsInventory newInventory = new WmsInventory();
            BeanUtils.copyProperties(inventoryTransParam, newInventory);
            newInventory.setOwnerId(product.getOwnerId());
            newInventory.setLocationCode(targetLocationCode);
            newInventory.setStockQuantity(execQuantity);
            newInventory.setAvailableQuantity("1".equals(isSellable) ? execQuantity : 0);
            newInventory.setAllocatedQuantity(0);
            newInventory.setIsSellable(isSellable);
            newInventory.setStockInTime(inventoryTransParam.getOperationTime());
            wmsInventoryService.save(newInventory);
        } else {
            wmsInventoryService.update(new LambdaUpdateWrapper<WmsInventory>()
                    .eq(WmsInventory::getId, targetInventory.getId())
                    .setSql("stock_quantity = stock_quantity + " + execQuantity)
                    .setSql("1".equals(isSellable), "available_quantity = available_quantity + " + execQuantity));
        }

        // -------------------------- 第四步：写入库存变更表 --------------------------
        WmsInventoryTrans transRecord = new WmsInventoryTrans();
        BeanUtils.copyProperties(inventoryTransParam, transRecord);
        transRecord.setLocationCode(targetLocationCode);
        transRecord.setCreateBy(inventoryTransParam.getOperator());
        transRecord.setCreateTime(new Date());
        transRecord.setUpdateBy(inventoryTransParam.getOperator());
        transRecord.setUpdateTime(new Date());
        transRecord.setChangeQuantity(execQuantity);
        transRecord.setTransactionTime(inventoryTransParam.getOperationTime());
        transRecord.setTransactionType(inventoryTransParam.getTransactionType());
        // 备注里写清楚这批货从哪挪到哪
        String remarks = "上架,库存从" + sourceLocationCode + "转移到" + targetLocationCode;
        if (StringUtils.isNotEmpty(inventoryTransParam.getRemarks())) {
            remarks = remarks + ",入库单:" + inventoryTransParam.getRemarks();
        }
        transRecord.setRemarks(remarks);
        this.save(transRecord);
    }
}
