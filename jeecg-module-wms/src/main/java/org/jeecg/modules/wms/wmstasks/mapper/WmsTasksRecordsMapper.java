package org.jeecg.modules.wms.wmstasks.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;
import org.jeecg.modules.wms.wmstasks.entity.WmsTasksRecords;

import java.util.List;

/**
 * @Description: 任务执行记录表
 * @Author: jeecg-boot
 * @Date:   2026-10-26
 * @Version: V1.0
 */
public interface WmsTasksRecordsMapper extends BaseMapper<WmsTasksRecords> {

    /**
     * 查询执行记录，顺带把商品、货主、仓库和入库单号带出来
     *
     * @param wmsTasksRecords 查询条件
     * @return 记录列表
     */
    List<WmsTasksRecords> queryList(@Param("wmsTasksRecords") WmsTasksRecords wmsTasksRecords);

}
