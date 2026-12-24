package org.jeecg.modules.wms.wmstasks.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import org.jeecg.modules.wms.wmstasks.entity.WmsTasks;
import com.baomidou.mybatisplus.extension.service.IService;
import org.jeecg.modules.wms.wmstasks.entity.WmsTasksRecords;

/**
 * @Description: 任务表
 * @Author: jeecg-boot
 * @Date:   2026-10-26
 * @Version: V1.0
 */
public interface IWmsTasksService extends IService<WmsTasks> {
    /**
     * 创建收货任务
     * @param inOrderId 入库单ID（审核通过的入库单）
     * @param operator 执行人ID（谁来执行收货）
     */
    void createReceiveTask(String inOrderId, String operator);
    /**
     * 收货
     * @param wmsTasksRecords
     */
    void receive(WmsTasksRecords wmsTasksRecords);

    /**
     * 任务分页查询（收货、上架共用）
     */
    IPage<WmsTasks> list(WmsTasks wmsTasks, Integer pageNo, Integer pageSize);

    /**
     * 上架
     * @param wmsTasksRecords
     */
    void putaway(WmsTasksRecords wmsTasksRecords);
}
