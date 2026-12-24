package org.jeecg.modules.wms.wmstasks.service.impl;

import com.baomidou.mybatisplus.core.metadata.IPage;
import org.jeecg.modules.wms.wmstasks.entity.WmsTasksRecords;
import org.jeecg.modules.wms.wmstasks.mapper.WmsTasksRecordsMapper;
import org.jeecg.modules.wms.wmstasks.service.IWmsTasksRecordsService;
import org.springframework.stereotype.Service;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;

/**
 * @Description: 任务执行记录表
 * @Author: jeecg-boot
 * @Date:   2026-10-26
 * @Version: V1.0
 */
@Service
public class WmsTasksRecordsServiceImpl extends ServiceImpl<WmsTasksRecordsMapper, WmsTasksRecords> implements IWmsTasksRecordsService {

    @Override
    public IPage<WmsTasksRecords> pageList(WmsTasksRecords wmsTasksRecords, Integer pageNo, Integer pageSize) {
        // TODO 下一步实现：PageHelper + queryList 关联查询
        throw new UnsupportedOperationException("任务记录查询尚未实现");
    }
}
