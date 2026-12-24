package org.jeecg.modules.wms.wmstasks.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Param;
import org.jeecg.modules.wms.wmstasks.entity.WmsTasks;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

/**
 * @Description: 任务表
 * @Author: jeecg-boot
 * @Date:   2026-10-26
 * @Version: V1.0
 */
public interface WmsTasksMapper extends BaseMapper<WmsTasks> {

    /**
     * 查询任务列表，顺带把商品、货主、仓库和入库单号带出来
     *
     * @param wmsTasks 查询条件
     * @return 任务列表
     */
    List<WmsTasks> queryTaskList(@Param("wmsTasks") WmsTasks wmsTasks);

}
