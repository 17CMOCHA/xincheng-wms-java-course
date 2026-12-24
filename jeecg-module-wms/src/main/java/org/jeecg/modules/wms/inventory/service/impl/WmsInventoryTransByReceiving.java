package org.jeecg.modules.wms.inventory.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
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

@Service
public class WmsInventoryTransByReceiving extends ServiceImpl<WmsInventoryTransMapper, WmsInventoryTrans> implements IWmsInventoryTransService {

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
        // 1. 非空校验：目标储位、商品ID、执行数量、是否可售必须传
        if (StringUtils.isEmpty(inventoryTransParam.getTargetLocationCode())
                || StringUtils.isEmpty(inventoryTransParam.getProductId())
                || inventoryTransParam.getExecQuantity() == null
                || StringUtils.isEmpty(inventoryTransParam.getIsSellable())) {
            throw new JeecgBootException("目标储位、商品id、执行数量、是否可售不能为空");
        }

        // 2. 校验商品和储位的合法性（防止传不存在的ID）
        WmsProducts product = wmsProductsService.getById(inventoryTransParam.getProductId());
        if (product == null) {
            throw new JeecgBootException("商品ID[" + inventoryTransParam.getProductId() + "]不存在");
        }
        WmsStorageLocations location = wmsStorageLocationsService.getOne(
                new LambdaQueryWrapper<WmsStorageLocations>().eq(WmsStorageLocations::getLocationCode, inventoryTransParam.getTargetLocationCode())
        );
        if (location == null) {
            throw new JeecgBootException("储位编码[" + inventoryTransParam.getTargetLocationCode() + "]不存在");
        }


        // -------------------------- 第二步：查询是否已有库存 --------------------------
        // 根据唯一约束查询库存
        WmsInventory existingInventory = wmsInventoryService.getInventoryByUniqueKey(
                inventoryTransParam.getProductId(), inventoryTransParam.getTargetLocationCode(), inventoryTransParam.getBatchNumber()
        );

        // -------------------------- 第三步：新增/更新库存 --------------------------
        if (existingInventory == null) {
            // 情况1：没有库存 → 新增库存记录
            WmsInventory newInventory = new WmsInventory();
            // 1. 复制参数中的基础信息（商品、仓库、储位、批次等）
            BeanUtils.copyProperties(inventoryTransParam, newInventory);
            // 2. 补充商品关联的货主（从商品表获取）
            newInventory.setOwnerId(product.getOwnerId());
            // 3. 设置库存数量：
            newInventory.setStockQuantity(inventoryTransParam.getExecQuantity());// 在库数量=本次收货数量
            newInventory.setLocationCode(inventoryTransParam.getTargetLocationCode());
            //如果储位是可售库存，则设置可用库存为数量
            newInventory.setAvailableQuantity("1".equals(inventoryTransParam.getIsSellable()) ? inventoryTransParam.getExecQuantity() : 0);
            newInventory.setAllocatedQuantity(0);
            // 4. 设置入库时间和是否可售
            newInventory.setIsSellable(inventoryTransParam.getIsSellable());
            newInventory.setStockInTime(inventoryTransParam.getOperationTime());
            // 5. 保存新库存记录
            wmsInventoryService.save(newInventory);
        } else {
            // 情况2：已有库存 → 更新库存数量（累加）
            LambdaUpdateWrapper<WmsInventory> updateWrapper = new LambdaUpdateWrapper<WmsInventory>()
                    .eq(WmsInventory::getId, existingInventory.getId())// 只更新这条库存记录
                    // 1. 在库数量累加：原数量 + 本次收货数量
                    .setSql("stock_quantity = stock_quantity + " + inventoryTransParam.getExecQuantity())
                    // 2. 可用数量：只有良品才累加，不良品不更新
                    .setSql("1".equals(inventoryTransParam.getIsSellable()), "available_quantity = available_quantity + " + inventoryTransParam.getExecQuantity());
            // 执行更新
            wmsInventoryService.update(updateWrapper);
        }

        // -------------------------- 第四步：写入库存变更表 --------------------------
        // 1. 构建库存变更记录对象
        WmsInventoryTrans transRecord = new WmsInventoryTrans();
        // 2. 复制参数中的基础信息（创建人、商品、储位、批次、变更类型等）
        BeanUtils.copyProperties(inventoryTransParam, transRecord);
        // 3. 补充必要字段（根据wms_inventory_trans表结构）
        BeanUtils.copyProperties(inventoryTransParam, transRecord);
        transRecord.setLocationCode( inventoryTransParam.getTargetLocationCode());
        transRecord.setCreateBy(inventoryTransParam.getOperator()); // 执行人作为创建人
        transRecord.setCreateTime(new Date()); // 当前时间作为创建时间
        transRecord.setUpdateBy(inventoryTransParam.getOperator());
        transRecord.setUpdateTime(new Date());
        transRecord.setChangeQuantity(inventoryTransParam.getExecQuantity()); // 变更数量=本次执行数量
        transRecord.setTransactionTime(inventoryTransParam.getOperationTime()); // 变更时间=执行时间
        transRecord.setTransactionType(inventoryTransParam.getTransactionType()); // 类型
        transRecord.setRemarks("收货,向库存新增记录,入库单:" + inventoryTransParam.getRemarks()); //备注
        // 4. 保存库存变更记录
        this.save(transRecord);
    }
}