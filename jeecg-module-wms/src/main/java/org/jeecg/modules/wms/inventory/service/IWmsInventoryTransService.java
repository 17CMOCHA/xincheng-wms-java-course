package org.jeecg.modules.wms.inventory.service;

import org.jeecg.modules.wms.inventory.entity.WmsInventoryTrans;
import com.baomidou.mybatisplus.extension.service.IService;
import org.jeecg.modules.wms.inventory.vo.WmsInventoryTransParam;

/**
 * @Description: 库存变更表
 * @Author: jeecg-boot
 * @Date:   2026-12-14
 * @Version: V1.0
 */
public interface IWmsInventoryTransService extends IService<WmsInventoryTrans> {
    /**
     * 库存变更（通用：收货、上架、拣货等）
     * @param inventoryTransParam
     */
    public void transfer(WmsInventoryTransParam inventoryTransParam);
}
