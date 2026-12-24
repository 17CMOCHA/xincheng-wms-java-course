package org.jeecg.modules.wms.inventory.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import org.jeecg.modules.wms.inventory.entity.WmsInventory;
import com.baomidou.mybatisplus.extension.service.IService;

/**
 * @Description: 库存表
 * @Author: jeecg-boot
 * @Date:   2026-12-14
 * @Version: V1.0
 */
public interface IWmsInventoryService extends IService<WmsInventory> {

    /**
     * 根据 商品ID + 储位 + 批次 查唯一库存记录
     */
    WmsInventory getInventoryByUniqueKey(String productId, String locationCode, String batchNumber);

    /**
     * 库存综合查询
     */
    IPage<WmsInventory> queryList(WmsInventory wmsInventory, Integer pageNo, Integer pageSize);
}
