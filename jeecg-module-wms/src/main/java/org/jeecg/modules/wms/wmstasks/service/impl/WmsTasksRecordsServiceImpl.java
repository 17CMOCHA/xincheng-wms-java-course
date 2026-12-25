package org.jeecg.modules.wms.wmstasks.service.impl;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.PageDTO;
import org.jeecg.modules.wms.wmstasks.entity.WmsTasksRecords;
import org.jeecg.modules.wms.wmstasks.mapper.WmsTasksRecordsMapper;
import org.jeecg.modules.wms.wmstasks.service.IWmsTasksRecordsService;
import org.springframework.stereotype.Service;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.github.pagehelper.Page;
import com.github.pagehelper.PageHelper;

import java.util.List;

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
        // 分页交给 PageHelper，查询语句里已经关联好商品、货主、仓库和入库单号
        Page<WmsTasksRecords> page = PageHelper.startPage(pageNo, pageSize);
        List<WmsTasksRecords> list = baseMapper.queryList(wmsTasksRecords);
        PageDTO<WmsTasksRecords> pageDTO = new PageDTO<>();
        pageDTO.setRecords(list);
        pageDTO.setTotal(page.getTotal());
        pageDTO.setSize(page.getPageSize());
        pageDTO.setCurrent(page.getPageNum());
        pageDTO.setPages(page.getPages());
        return pageDTO;
    }
}
