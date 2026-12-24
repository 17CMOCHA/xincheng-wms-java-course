package org.jeecg.modules.wms.inorder.service;

import org.jeecg.modules.wms.inorder.entity.WmsStockInOrderItems;
import com.baomidou.mybatisplus.extension.service.IService;
import java.util.List;

/**
 * @Description: 入库单明细
 * @Author: jeecg-boot
 * @Date:   2026-09-28
 * @Version: V1.0
 */
public interface IWmsStockInOrderItemsService extends IService<WmsStockInOrderItems> {

	/**
	 * 通过主表id查询子表数据
	 *
	 * @param mainId 主表id
	 * @return List<WmsStockInOrderItems>
	 */
	public List<WmsStockInOrderItems> selectByMainId(String mainId);
    void updateReceivedStatus(String stockInOrderItemId);

    /**
     * 按上架记录回写明细的已上架数量，良品上完就把状态置上架完成
     *
     * @param stockInOrderItemId 入库单明细id
     */
    void updatePutawayStatus(String stockInOrderItemId);
}
