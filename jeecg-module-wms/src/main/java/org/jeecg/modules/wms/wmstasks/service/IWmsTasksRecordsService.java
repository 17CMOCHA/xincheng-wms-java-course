package org.jeecg.modules.wms.wmstasks.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import org.jeecg.modules.wms.wmstasks.entity.WmsTasksRecords;
import com.baomidou.mybatisplus.extension.service.IService;

/**
 * @Description: 任务执行记录表
 * @Author: jeecg-boot
 * @Date:   2026-10-26
 * @Version: V1.0
 */
public interface IWmsTasksRecordsService extends IService<WmsTasksRecords> {

    /**
     * 任务执行记录分页查询（收货记录、上架记录共用）
     */
    IPage<WmsTasksRecords> pageList(WmsTasksRecords wmsTasksRecords, Integer pageNo, Integer pageSize);
}
