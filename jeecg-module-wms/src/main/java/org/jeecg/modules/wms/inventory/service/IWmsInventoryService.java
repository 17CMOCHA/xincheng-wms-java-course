package org.jeecg.modules.wms.inventory.service;

import org.jeecg.modules.wms.inventory.entity.WmsInventory;
import com.baomidou.mybatisplus.extension.service.IService;

/**
 * @Description: 库存表
 * @Author: jeecg-boot
 * @Date:   2026-12-14
 * @Version: V1.0
 */
public interface IWmsInventoryService extends IService<WmsInventory> {
    WmsInventory getInventoryByUniqueKey(String productId, String locationCode, String batchNumber);
}
