package org.jeecg.modules.wms.inorder.controller;

import com.alibaba.druid.util.StringUtils;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.jeecg.common.api.vo.Result;
import org.jeecg.common.aspect.annotation.AutoLog;
import org.jeecg.common.system.query.QueryGenerator;
import org.jeecg.modules.wms.config.WarehouseDictEnum;
import org.jeecg.modules.wms.wmstasks.entity.WmsTasks;
import org.jeecg.modules.wms.wmstasks.entity.WmsTasksRecords;
import org.jeecg.modules.wms.wmstasks.service.IWmsTasksRecordsService;
import org.jeecg.modules.wms.wmstasks.service.IWmsTasksService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

/**
 * @Description: 收货任务接口类
 * @Author: jeecg-boot
 * @Date:   2025-08-05
 * @Version: V1.0
 */
@Tag(name="任务表")
@RestController
@RequestMapping("/inorder/receiveTasks")
@Slf4j
public class ReceiveTasksController  {
    @Autowired
    private IWmsTasksService wmsTasksService;

    @Autowired
    private IWmsTasksRecordsService wmsTasksRecordsService;

    /**
     * 待收货任务查询
     *
     * @param wmsTasks
     * @param pageNo
     * @param pageSize
     * @param req
     * @return
     */
    @Operation(summary="待收货任务查询")
    @GetMapping(value = "/list")
    public Result<IPage<WmsTasks>> queryPageList(WmsTasks wmsTasks,
                                                 @RequestParam(name="pageNo", defaultValue="1") Integer pageNo,
                                                 @RequestParam(name="pageSize", defaultValue="10") Integer pageSize,
                                                 HttpServletRequest req) {
        // 只查收货任务，避免把上架任务混进来
        wmsTasks.setTaskType(WarehouseDictEnum.TASK_TYPE_RECEIVING.getCode());
        QueryWrapper<WmsTasks> queryWrapper = QueryGenerator.initQueryWrapper(wmsTasks, req.getParameterMap());
        Page<WmsTasks> page = new Page<WmsTasks>(pageNo, pageSize);
        IPage<WmsTasks> pageList = wmsTasksService.page(page, queryWrapper);
        return Result.OK(pageList);
    }

    @Operation(summary="收货记录查询")
    @GetMapping(value = "/records")
    public Result<IPage<WmsTasksRecords>> records(WmsTasksRecords wmsTasksRecords,
                                                  @RequestParam(name="pageNo", defaultValue="1") Integer pageNo,
                                                  @RequestParam(name="pageSize", defaultValue="10") Integer pageSize,
                                                  HttpServletRequest req) {
        QueryWrapper<WmsTasksRecords> queryWrapper = QueryGenerator.initQueryWrapper(wmsTasksRecords, req.getParameterMap());
        Page<WmsTasksRecords> page = new Page<WmsTasksRecords>(pageNo, pageSize);
        IPage<WmsTasksRecords> pageList = wmsTasksRecordsService.page(page, queryWrapper);
        return Result.OK(pageList);
    }

    /**
     * 创建收货任务
     * 参数： 入库单id,执行人
     */

    @AutoLog(value = "创建收货任务")
    @Operation(summary = "创建收货任务")
    @RequiresPermissions("inorder:receive_task:add") // 权限控制：只有有权限的人才能创建
    @PostMapping("/add")
    public Result<String> createReceiveTask(@RequestParam String orderIds, @RequestParam String operator) {
        // 1. 入参校验（避免空值）
        if (StringUtils.isEmpty(orderIds) || StringUtils.isEmpty(operator)) {
            return Result.error("入库单ID和执行人不能为空");
        }

        // 2. 拆分多个入库单ID（支持批量创建）
        String[] inOrderIds = orderIds.split(",");

        for (String inOrderId : inOrderIds) {
            wmsTasksService.createReceiveTask(inOrderId.trim(), operator);
        }
        return Result.OK("收货任务创建成功");
    }


    /**
     *   收货
     *
     * @param wmsTasksRecords
     * @return
     */
    @AutoLog(value = "收货")
    @Operation(summary="收货")
    @RequiresPermissions("inorder:receive_task:addRecords")
    @PostMapping("/addRecords")
    public Result<String> addRecords(@RequestBody WmsTasksRecords wmsTasksRecords) {
        // 前端传的"id"实际是任务ID，要转存到taskId字段
        String taskId = wmsTasksRecords.getId();
        wmsTasksRecords.setTaskId(taskId);
        wmsTasksRecords.setId(null); // 清空ID，避免覆盖已有记录
        wmsTasksService.receive(wmsTasksRecords);
        return Result.OK("添加成功！");
    }

    /**
     * 通过id查询
     *
     * @param id
     * @return
     */
    //@AutoLog(value = "任务表-通过id查询")
    @Operation(summary="任务表-通过id查询")
    @GetMapping(value = "/queryById")
    public Result<WmsTasks> queryById(@RequestParam(name="id",required=true) String id) {
        WmsTasks wmsTasks = wmsTasksService.getById(id);
        if(wmsTasks==null) {
            return Result.error("未找到对应数据");
        }
        return Result.OK(wmsTasks);
    }


}