package org.jeecg.modules.wms.inventory.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.StringUtils;
import org.jeecg.modules.wms.inventory.entity.WmsInventory;
import org.jeecg.modules.wms.inventory.mapper.WmsInventoryMapper;
import org.jeecg.modules.wms.inventory.service.IWmsInventoryService;
import org.springframework.stereotype.Service;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;

/**
 * @Description: 库存表
 * @Author: jeecg-boot
 * @Date:   2026-12-14
 * @Version: V1.0
 */
@Service
public class WmsInventoryServiceImpl extends ServiceImpl<WmsInventoryMapper, WmsInventory> implements IWmsInventoryService {
    @Override
    public WmsInventory getInventoryByUniqueKey(String productId, String locationCode, String batchNumber) {
        // 构造查询条件：严格匹配"商品ID+储位+批次"
        LambdaQueryWrapper<WmsInventory> query = new LambdaQueryWrapper<WmsInventory>()
                .eq(WmsInventory::getProductId, productId)
                .eq(WmsInventory::getLocationCode, locationCode);

        // 批次号可能为空，空时匹配空字符串（避免null导致查询失败）
        if (StringUtils.isNotEmpty(batchNumber)) {
            query.eq(WmsInventory::getBatchNumber, batchNumber);
        } else {
            query.eq(WmsInventory::getBatchNumber, "");
        }

        // 返回唯一的库存记录（因为有唯一约束，最多一条）
        return getOne(query);
    }

    @Override
    public IPage<WmsInventory> queryList(WmsInventory wmsInventory, Integer pageNo, Integer pageSize) {
        // TODO 下一步实现：PageHelper + queryList 关联查询
        throw new UnsupportedOperationException("库存查询尚未实现");
    }
}
