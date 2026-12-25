package org.jeecg.modules.wms.inventory.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Param;
import org.jeecg.modules.wms.inventory.entity.WmsInventory;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

/**
 * @Description: 库存表
 * @Author: jeecg-boot
 * @Date:   2026-12-14
 * @Version: V1.0
 */
public interface WmsInventoryMapper extends BaseMapper<WmsInventory> {

    /**
     * 库存综合查询，关联商品、货主、储位、库区和仓库
     *
     * @param wmsInventory 查询条件
     * @return 库存列表
     */
    List<WmsInventory> queryList(@Param("wmsInventory") WmsInventory wmsInventory);

}