<template>
  <div class="page">
    <h2 class="page-title">社区嵌入式养老服务中心（预约服务 → 中心执行 → 服务记录 → 家属评价）</h2>

    <div v-if="center.name" class="card center-card">
      <div class="center-main">
        <strong>{{ center.name }}</strong>
        <span>{{ center.tagline }}</span>
      </div>
      <div class="center-meta">
        <span>地址：{{ center.address }}</span>
        <span>电话：{{ center.phone }}</span>
        <span class="unify-tip">食堂管吃 · 邻里互助管帮 · 养老中心管照护（统一进老人档案）</span>
      </div>
      <p class="center-intro">{{ center.intro }}</p>
    </div>

    <div class="stat-row">
      <div class="stat-card"><strong>{{ statusCounts['待确认'] || 0 }}</strong><span>待确认</span><small>等待管理员确认安排</small></div>
      <div class="stat-card"><strong>{{ statusCounts['已安排'] || 0 }}</strong><span>已安排</span><small>等待中心执行签到</small></div>
      <div class="stat-card"><strong>{{ statusCounts['服务中'] || 0 }}</strong><span>服务中</span><small>已签到，待填写小结</small></div>
      <div class="stat-card"><strong>{{ statusCounts['已完成'] || 0 }}</strong><span>已完成</span><small>待家属评价</small></div>
      <div class="stat-card"><strong>{{ statusCounts['已评价'] || 0 }}</strong><span>已评价</span><small>闭环完成</small></div>
      <div class="stat-card"><strong>{{ avgRating || '—' }}</strong><span>平均评价</span><small>1-5 星</small></div>
    </div>

    <el-tabs v-model="tab" class="nursing-tabs">
      <!-- ============ 预约服务 ============ -->
      <el-tab-pane label="预约服务" name="visits">
        <div class="toolbar">
          <el-radio-group v-model="statusFilter" size="small">
            <el-radio-button label="">全部（{{ counts['总预约'] || 0 }}）</el-radio-button>
            <el-radio-button v-for="s in statuses" :key="s" :label="s">{{ s }}（{{ statusCounts[s] || 0 }}）</el-radio-button>
          </el-radio-group>
          <el-button size="small" @click="load">刷新</el-button>
        </div>

        <el-table :data="filteredVisits" stripe style="width:100%">
          <el-table-column prop="id" label="单号" width="70" />
          <el-table-column label="老人" width="110">
            <template #default="{ row }">
              <strong>{{ row.elderly_name || '—' }}</strong>
              <div class="muted small">{{ row.contact_name }} {{ row.contact_phone }}</div>
            </template>
          </el-table-column>
          <el-table-column label="服务项目" min-width="150">
            <template #default="{ row }">
              <strong>{{ row.service_name }}</strong>
              <div><el-tag size="small" :type="row.serve_mode === '上门服务' ? 'warning' : ''">{{ row.serve_mode }}</el-tag></div>
            </template>
          </el-table-column>
          <el-table-column label="服务时间" width="190">
            <template #default="{ row }">
              <div>{{ row.service_date }}<template v-if="row.end_date"> 至 {{ row.end_date }}</template></div>
              <div class="muted small">{{ row.time_slot }}</div>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="90">
            <template #default="{ row }">
              <el-tag size="small" :type="tagType(row.status)">{{ row.status }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="服务记录" min-width="200">
            <template #default="{ row }">
              <div v-if="row.review_note" class="trace-mini"><b>确认：</b>{{ row.review_note }}</div>
              <div v-if="row.service_record" class="trace-mini"><b>签到：</b>{{ row.service_record }}</div>
              <div v-if="row.service_summary" class="trace-mini"><b>小结：</b>{{ row.service_summary }}</div>
              <div v-if="row.evaluate" class="trace-mini eval"><b>评价：</b>{{ '★'.repeat(row.rating || 0) }} {{ row.evaluate }}</div>
              <span v-if="!row.review_note && !row.service_record && !row.service_summary && !row.evaluate" class="muted">—</span>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="300">
            <template #default="{ row }">
              <el-button size="small" plain @click="showTimeline(row)">时间线</el-button>
              <el-button v-if="row.status === '待确认'" size="small" type="primary" @click="openConfirm(row)">确认安排</el-button>
              <el-button v-if="row.status === '已安排'" size="small" type="success" @click="openStart(row)">开始服务</el-button>
              <el-button v-if="row.status === '服务中'" size="small" type="warning" @click="openComplete(row)">完成并小结</el-button>
              <el-button v-if="row.status === '待确认' || row.status === '已安排'" size="small" type="danger" plain @click="cancelVisit(row)">取消</el-button>
            </template>
          </el-table-column>
        </el-table>
        <div v-if="!filteredVisits.length" class="empty-tip">当前筛选下暂无服务预约</div>
      </el-tab-pane>

      <!-- ============ 服务清单 ============ -->
      <el-tab-pane label="社区养老服务清单" name="services">
        <div class="toolbar">
          <p class="muted" style="margin:0">统一由社区嵌入式养老服务中心提供：日间照料、助浴、康复护理、助餐、陪伴读报、喘息服务（短期托养）。</p>
          <el-button type="primary" size="small" @click="openService()">新增服务项目</el-button>
        </div>
        <el-table :data="services" stripe style="width:100%">
          <el-table-column label="服务项目" width="160">
            <template #default="{ row }">
              <strong>{{ row.icon }} {{ row.name }}</strong>
              <div class="muted small">{{ row.category }} · 排序 {{ row.sort_no }}</div>
            </template>
          </el-table-column>
          <el-table-column prop="duration" label="时长" width="170" />
          <el-table-column prop="content" label="服务内容" min-width="220" />
          <el-table-column prop="suitable" label="适合人群" min-width="160" />
          <el-table-column prop="notice" label="注意事项" min-width="220" />
          <el-table-column label="操作" width="150">
            <template #default="{ row }">
              <el-button size="small" @click="openService(row)">编辑</el-button>
              <el-button size="small" type="danger" plain @click="deleteService(row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <!-- ============ 政策速查 ============ -->
      <el-tab-pane label="政策速查" name="policies">
        <div class="toolbar">
          <p class="muted" style="margin:0">政策速查为纯查询工具，居民端按年龄与身体状态筛选展示，不涉及申请与缴费。</p>
          <el-button type="primary" size="small" @click="openPolicy()">新增政策</el-button>
        </div>
        <el-table :data="policies" stripe style="width:100%">
          <el-table-column label="政策名称" min-width="200">
            <template #default="{ row }">
              <strong>{{ row.icon }} {{ row.title }}</strong>
              <div class="muted small">{{ row.category }} · 排序 {{ row.sort_no }}</div>
            </template>
          </el-table-column>
          <el-table-column label="适用年龄" width="100">
            <template #default="{ row }">{{ row.age_min }}-{{ row.age_max }} 岁</template>
          </el-table-column>
          <el-table-column prop="suitable_statuses" label="适用身体状态" width="150" />
          <el-table-column prop="summary" label="政策简介" min-width="220" />
          <el-table-column label="状态" width="80">
            <template #default="{ row }">
              <el-tag size="small" :type="row.status === '启用' ? 'success' : 'info'">{{ row.status }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="150">
            <template #default="{ row }">
              <el-button size="small" @click="openPolicy(row)">编辑</el-button>
              <el-button size="small" type="danger" plain @click="deletePolicy(row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <!-- ============ 便民信息 ============ -->
      <el-tab-pane label="便民信息" name="convenience">
        <el-tabs v-model="convenienceTab" type="card">
          <el-tab-pane label="通知公告" name="notices">
            <div class="toolbar">
              <p class="muted" style="margin:0">停水停电、社区通知等统一在「公告宣传」中维护；发布后的停水停电紧急公告会在居民端首页、便民信息页显示横幅与角标，社区养老页保留兜底横幅。</p>
              <div>
                <el-button size="small" @click="loadNoticesAdmin">刷新</el-button>
                <el-button type="primary" size="small" @click="goNotices()">去公告管理发布/编辑</el-button>
              </div>
            </div>
            <el-table :data="adminNotices" size="small" stripe style="width:100%">
              <el-table-column prop="id" label="ID" width="65" />
              <el-table-column prop="title" label="标题" min-width="200" />
              <el-table-column label="类型" width="105">
                <template #default="{ row }">
                  <el-tag size="small" :type="row.type === '停水停电' ? 'danger' : 'info'">{{ row.type }}</el-tag>
                </template>
              </el-table-column>
              <el-table-column label="等级" width="80">
                <template #default="{ row }">
                  <el-tag size="small" :type="row.level === '紧急' ? 'danger' : (row.level === '重要' ? 'warning' : 'info')">{{ row.level || '普通' }}</el-tag>
                </template>
              </el-table-column>
              <el-table-column prop="area" label="影响范围" width="120" />
              <el-table-column label="生效时间" width="190">
                <template #default="{ row }">
                  <span v-if="row.effectiveStart || row.effectiveEnd" class="small">{{ row.effectiveStart || '—' }}<br />至 {{ row.effectiveEnd || '—' }}</span>
                  <span v-else class="muted">—</span>
                </template>
              </el-table-column>
              <el-table-column label="状态" width="85">
                <template #default="{ row }">
                  <el-tag size="small" :type="row.status === '已发布' ? 'success' : 'info'">{{ row.status || '已发布' }}</el-tag>
                </template>
              </el-table-column>
              <el-table-column label="置顶" width="65">
                <template #default="{ row }">{{ row.pinned ? '是' : '否' }}</template>
              </el-table-column>
              <el-table-column label="操作" width="90">
                <template #default="{ row }">
                  <el-button size="small" @click="goNotices(row)">编辑</el-button>
                </template>
              </el-table-column>
            </el-table>
            <div v-if="!adminNotices.length" class="empty-tip">暂无通知公告</div>
          </el-tab-pane>

          <el-tab-pane label="便民电话" name="phones">
            <div class="toolbar">
              <p class="muted" style="margin:0">居民端「社区养老 → 便民信息 → 便民电话」展示启用中的电话，支持分类筛选、搜索、一键拨打与语音朗读；110/119/120/12345 由居民端固定展示。</p>
              <div>
                <el-button size="small" @click="loadContacts">刷新</el-button>
                <el-button type="primary" size="small" @click="openContact()">新增便民电话</el-button>
              </div>
            </div>
            <el-table :data="contacts" size="small" stripe style="width:100%">
              <el-table-column prop="name" label="名称" width="150" />
              <el-table-column prop="category" label="分类" width="95" />
              <el-table-column prop="phone" label="电话号码" width="140" />
              <el-table-column prop="org" label="所属单位" min-width="150" />
              <el-table-column prop="service_area" label="服务范围/时段" width="150" />
              <el-table-column prop="remark" label="服务内容" min-width="200" />
              <el-table-column prop="sort_no" label="排序" width="65" />
              <el-table-column label="状态" width="75">
                <template #default="{ row }">
                  <el-tag size="small" :type="row.status === '启用' ? 'success' : 'info'">{{ row.status }}</el-tag>
                </template>
              </el-table-column>
              <el-table-column label="操作" width="140" fixed="right">
                <template #default="{ row }">
                  <el-button size="small" @click="openContact(row)">编辑</el-button>
                  <el-button size="small" type="danger" plain @click="deleteContact(row)">删除</el-button>
                </template>
              </el-table-column>
            </el-table>
            <div v-if="!contacts.length" class="empty-tip">暂无便民电话，点击右上角“新增便民电话”添加</div>
          </el-tab-pane>
        </el-tabs>
      </el-tab-pane>

      <!-- ============ 公共空间 360° ============ -->
      <el-tab-pane label="公共空间 360°" name="space">
        <div class="toolbar">
          <p class="muted" style="margin:0">维护全景点位与热点（水平角度 -180~180，0 为画面正中；俯仰角度 -90~90，正数向上）；居民端点击隐患热点可直接跳转公共报修。</p>
          <div>
            <el-button size="small" @click="loadSpaces">刷新</el-button>
            <el-button type="primary" size="small" @click="openSpace()">新增点位</el-button>
          </div>
        </div>
        <div v-if="!spaces.length" class="empty-tip">暂未配置全景点位，点击“新增点位”上传全景图并标注热点。</div>
        <div v-for="s in spaces" :key="s.id" class="space-card">
          <div class="space-head">
            <div class="space-thumb">
              <img v-if="s.panorama_url" :src="assetUrl(s.panorama_url)" alt="全景图" />
              <span v-else>无图</span>
            </div>
            <div class="space-meta">
              <div class="space-title">
                <strong>{{ s.name }}</strong>
                <el-tag size="small" :type="s.status === '启用' ? 'success' : 'info'">{{ s.status }}</el-tag>
                <el-tag size="small" type="info">{{ s.space_type }}</el-tag>
                <span class="muted small">排序 {{ s.sort_no }} · 初始视角 水平 {{ s.init_yaw }}° 俯仰 {{ s.init_pitch }}°</span>
              </div>
              <div class="muted small">{{ s.building || '' }}{{ s.unit || '' }}{{ s.floor || '' }}{{ s.remark ? ' · ' + s.remark : '' }}</div>
              <div class="muted small">全景图：{{ s.panorama_url }}</div>
            </div>
            <div class="space-actions">
              <el-button size="small" @click="openSpace(s)">编辑点位</el-button>
              <el-button size="small" type="danger" plain @click="deleteSpace(s)">删除点位</el-button>
              <el-button size="small" type="primary" @click="openHotspot(null, s)">新增热点</el-button>
            </div>
          </div>
          <el-table :data="s.hotspots || []" size="small" stripe style="width:100%;margin-top:10px">
            <el-table-column prop="id" label="ID" width="60" />
            <el-table-column label="类型" width="80">
              <template #default="{ row }">
                <el-tag size="small" :type="hotspotTag(row.hotspot_type)">{{ row.hotspot_type }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="title" label="标题" min-width="170" />
            <el-table-column prop="description" label="说明" min-width="220" />
            <el-table-column label="角度" width="130">
              <template #default="{ row }">水平 {{ row.yaw }}°<br />俯仰 {{ row.pitch }}°</template>
            </el-table-column>
            <el-table-column label="目标点位/等级" width="130">
              <template #default="{ row }">
                <span v-if="row.hotspot_type === '导览'">{{ spaceName(row.target_space_id) }}</span>
                <span v-else-if="row.hotspot_type === '隐患'">{{ row.severity || '一般' }}</span>
                <span v-else class="muted">—</span>
              </template>
            </el-table-column>
            <el-table-column label="状态" width="75">
              <template #default="{ row }">
                <el-tag size="small" :type="row.status === '启用' ? 'success' : 'info'">{{ row.status }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="关联报修" width="110">
              <template #default="{ row }">
                <span v-if="row.related_request_id">#{{ row.related_request_id }} {{ row.request_status || '' }}</span>
                <span v-else class="muted">—</span>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="140" fixed="right">
              <template #default="{ row }">
                <el-button size="small" @click="openHotspot(row, s)">编辑</el-button>
                <el-button size="small" type="danger" plain @click="deleteHotspot(row)">删除</el-button>
              </template>
            </el-table-column>
          </el-table>
        </div>
      </el-tab-pane>
    </el-tabs>

    <!-- 确认安排弹窗 -->
    <el-dialog v-model="confirmDlg.visible" title="确认并安排服务" width="540px">
      <div v-if="confirmDlg.row" class="dlg-head">
        <b>{{ confirmDlg.row.elderly_name }}</b> · {{ confirmDlg.row.service_name }}（{{ confirmDlg.row.serve_mode }}）
      </div>
      <el-form label-width="96px" size="small">
        <el-form-item label="服务方式">
          <el-radio-group v-model="confirmDlg.form.serveMode">
            <el-radio label="到点服务">到点服务</el-radio>
            <el-radio label="上门服务" :disabled="isRespiteName(confirmDlg.row && confirmDlg.row.service_name)">上门服务</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item :label="isRespiteName(confirmDlg.row && confirmDlg.row.service_name) ? '托养开始日期' : '服务日期'">
          <el-date-picker v-model="confirmDlg.form.serviceDate" type="date" value-format="YYYY-MM-DD" :clearable="false" style="width:180px" />
        </el-form-item>
        <el-form-item v-if="isRespiteName(confirmDlg.row && confirmDlg.row.service_name)" label="托养结束日期">
          <el-date-picker v-model="confirmDlg.form.endDate" type="date" value-format="YYYY-MM-DD" :clearable="false" style="width:180px" />
        </el-form-item>
        <el-form-item label="服务时段">
          <el-select v-model="confirmDlg.form.timeSlot" style="width:210px">
            <el-option v-for="t in timeSlots" :key="t" :label="t" :value="t" />
          </el-select>
        </el-form-item>
        <el-form-item label="确认说明">
          <el-input type="textarea" :rows="3" v-model="confirmDlg.form.note" maxlength="300" placeholder="给家属的确认与安排说明" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="confirmDlg.visible = false">取消</el-button>
        <el-button type="primary" :loading="confirmDlg.saving" @click="submitConfirm">确认安排</el-button>
      </template>
    </el-dialog>

    <!-- 开始服务签到弹窗 -->
    <el-dialog v-model="startDlg.visible" title="开始服务并签到" width="480px">
      <div v-if="startDlg.row" class="dlg-head">
        <b>{{ startDlg.row.elderly_name }}</b> · {{ startDlg.row.service_name }} · {{ startDlg.row.serve_mode }}
        <div class="muted small">{{ startDlg.row.service_date }} {{ startDlg.row.time_slot }}</div>
      </div>
      <el-form label-width="84px" size="small">
        <el-form-item label="签到记录">
          <el-input type="textarea" :rows="3" v-model="startDlg.form.serviceRecord" maxlength="500"
                    placeholder="如：中心人员已到位，老人状态良好，开始服务" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="startDlg.visible = false">取消</el-button>
        <el-button type="success" :loading="startDlg.saving" @click="submitStart">签到并开始服务</el-button>
      </template>
    </el-dialog>

    <!-- 完成服务小结弹窗 -->
    <el-dialog v-model="completeDlg.visible" title="填写服务小结并完成" width="520px">
      <div v-if="completeDlg.row" class="dlg-head">
        <b>{{ completeDlg.row.elderly_name }}</b> · {{ completeDlg.row.service_name }} · {{ completeDlg.row.serve_mode }}
        <div v-if="completeDlg.row.service_record" class="muted small">签到：{{ completeDlg.row.service_record }}</div>
      </div>
      <el-form label-width="84px" size="small">
        <el-form-item label="服务小结" required>
          <el-input type="textarea" :rows="4" v-model="completeDlg.form.serviceSummary" maxlength="500"
                    placeholder="记录本次服务完成情况、老人状态与后续建议（必填）" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="completeDlg.visible = false">取消</el-button>
        <el-button type="warning" :loading="completeDlg.saving" @click="submitComplete">完成服务</el-button>
      </template>
    </el-dialog>

    <!-- 服务时间线 -->
    <el-dialog v-model="detail.visible" :title="detail.title" width="640px" top="6vh">
      <div v-if="detail.subtitle" class="tl-sub">{{ detail.subtitle }}</div>
      <el-timeline v-if="detail.items.length">
        <el-timeline-item v-for="(it, idx) in detail.items" :key="idx" :timestamp="it.time || '—'" :type="it.type" placement="top">
          <div class="tl-title">{{ it.title }}</div>
          <div v-for="(ln, j) in (it.lines || [])" :key="j" class="tl-line">{{ ln }}</div>
        </el-timeline-item>
      </el-timeline>
      <div v-else class="muted">暂无时间线记录</div>
      <template #footer><el-button @click="detail.visible = false">关闭</el-button></template>
    </el-dialog>

    <!-- 服务项目编辑 -->
    <el-dialog v-model="serviceDlg.visible" :title="serviceDlg.form.id ? '编辑服务项目' : '新增服务项目'" width="600px">
      <el-form label-width="90px" size="small">
        <el-form-item label="服务名称" required>
          <el-input v-model="serviceDlg.form.name" maxlength="100" placeholder="如：日间照料" />
        </el-form-item>
        <el-form-item label="服务类别" required>
          <el-select v-model="serviceDlg.form.category" style="width:200px">
            <el-option v-for="c in serviceCategories" :key="c" :label="c" :value="c" />
          </el-select>
        </el-form-item>
        <el-form-item label="服务内容" required>
          <el-input type="textarea" :rows="3" v-model="serviceDlg.form.content" maxlength="500" />
        </el-form-item>
        <el-form-item label="服务时长" required>
          <el-input v-model="serviceDlg.form.duration" maxlength="50" placeholder="如：约 60 分钟" />
        </el-form-item>
        <el-form-item label="适合人群" required>
          <el-input type="textarea" :rows="2" v-model="serviceDlg.form.suitable" maxlength="200" />
        </el-form-item>
        <el-form-item label="注意事项" required>
          <el-input type="textarea" :rows="3" v-model="serviceDlg.form.notice" maxlength="500" />
        </el-form-item>
        <el-form-item label="图标文字">
          <el-input v-model="serviceDlg.form.icon" maxlength="2" style="width:100px" placeholder="自动取首字" />
        </el-form-item>
        <el-form-item label="排序">
          <el-input-number v-model="serviceDlg.form.sortNo" :min="1" :max="99" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="serviceDlg.visible = false">取消</el-button>
        <el-button type="primary" :loading="serviceDlg.saving" @click="saveService">保存</el-button>
      </template>
    </el-dialog>

    <!-- 政策编辑 -->
    <el-dialog v-model="policyDlg.visible" :title="policyDlg.form.id ? '编辑政策' : '新增政策'" width="680px" top="5vh">
      <el-form label-width="100px" size="small">
        <el-form-item label="政策名称" required><el-input v-model="policyDlg.form.title" maxlength="100" /></el-form-item>
        <el-form-item label="政策分类"><el-input v-model="policyDlg.form.category" maxlength="30" placeholder="养老补贴" /></el-form-item>
        <el-form-item label="图标文字"><el-input v-model="policyDlg.form.icon" maxlength="2" style="width:100px" /></el-form-item>
        <el-form-item label="年龄范围">
          <el-input-number v-model="policyDlg.form.ageMin" :min="0" :max="120" /> -
          <el-input-number v-model="policyDlg.form.ageMax" :min="0" :max="120" />
        </el-form-item>
        <el-form-item label="适用身体状态">
          <el-input v-model="policyDlg.form.suitableStatuses" placeholder="不限 或 自理,半失能,失能,术后康复" />
        </el-form-item>
        <el-form-item label="政策简介" required><el-input type="textarea" :rows="2" v-model="policyDlg.form.summary" maxlength="300" /></el-form-item>
        <el-form-item label="待遇标准" required><el-input type="textarea" :rows="2" v-model="policyDlg.form.benefit" maxlength="300" /></el-form-item>
        <el-form-item label="所需材料" required><el-input type="textarea" :rows="2" v-model="policyDlg.form.materials" maxlength="500" /></el-form-item>
        <el-form-item label="办理渠道" required><el-input v-model="policyDlg.form.channel" maxlength="300" /></el-form-item>
        <el-form-item label="温馨提示"><el-input type="textarea" :rows="2" v-model="policyDlg.form.notice" maxlength="300" /></el-form-item>
        <el-form-item label="排序">
          <el-input-number v-model="policyDlg.form.sortNo" :min="1" :max="99" />
        </el-form-item>
        <el-form-item label="状态">
          <el-radio-group v-model="policyDlg.form.status">
            <el-radio label="启用">启用</el-radio>
            <el-radio label="停用">停用</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="policyDlg.visible = false">取消</el-button>
        <el-button type="primary" :loading="policyDlg.saving" @click="savePolicy">保存</el-button>
      </template>
    </el-dialog>

    <!-- 便民电话编辑 -->
    <el-dialog v-model="contactDlg.visible" :title="contactDlg.form.id ? '编辑便民电话' : '新增便民电话'" width="560px">
      <el-form label-width="96px" size="small">
        <el-form-item label="名称" required>
          <el-input v-model="contactDlg.form.name" maxlength="60" placeholder="如：社区卫生服务站" />
        </el-form-item>
        <el-form-item label="分类">
          <el-select v-model="contactDlg.form.category" style="width:200px">
            <el-option v-for="c in contactCategories" :key="c" :label="c" :value="c" />
          </el-select>
        </el-form-item>
        <el-form-item label="电话号码" required>
          <el-input v-model="contactDlg.form.phone" maxlength="30" placeholder="如：010-6789-1001 或 12345" />
        </el-form-item>
        <el-form-item label="所属单位">
          <el-input v-model="contactDlg.form.org" maxlength="100" />
        </el-form-item>
        <el-form-item label="服务范围">
          <el-input v-model="contactDlg.form.serviceArea" maxlength="100" placeholder="如：工作日 08:30-17:30" />
        </el-form-item>
        <el-form-item label="服务内容">
          <el-input v-model="contactDlg.form.remark" type="textarea" :rows="2" maxlength="255" placeholder="如：家庭医生签约、慢病随访" />
        </el-form-item>
        <el-form-item label="排序">
          <el-input-number v-model="contactDlg.form.sortNo" :min="0" :max="999" />
        </el-form-item>
        <el-form-item label="状态">
          <el-radio-group v-model="contactDlg.form.status">
            <el-radio label="启用">启用</el-radio>
            <el-radio label="停用">停用</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="contactDlg.visible = false">取消</el-button>
        <el-button type="primary" :loading="contactDlg.saving" @click="saveContact">保存</el-button>
      </template>
    </el-dialog>

    <!-- 全景点位编辑 -->
    <el-dialog v-model="spaceDlg.visible" :title="spaceDlg.form.id ? '编辑全景点位' : '新增全景点位'" width="640px" top="6vh">
      <el-form label-width="100px" size="small">
        <el-form-item label="点位名称" required>
          <el-input v-model="spaceDlg.form.name" maxlength="100" placeholder="如：3号楼2单元1层走廊" />
        </el-form-item>
        <el-row :gutter="10">
          <el-col :span="8"><el-form-item label="楼栋"><el-input v-model="spaceDlg.form.building" maxlength="50" placeholder="3号楼" /></el-form-item></el-col>
          <el-col :span="8"><el-form-item label="单元"><el-input v-model="spaceDlg.form.unit" maxlength="50" placeholder="2单元" /></el-form-item></el-col>
          <el-col :span="8"><el-form-item label="楼层"><el-input v-model="spaceDlg.form.floor" maxlength="20" placeholder="1层" /></el-form-item></el-col>
        </el-row>
        <el-form-item label="空间类型">
          <el-select v-model="spaceDlg.form.spaceType" style="width:200px">
            <el-option v-for="t in spaceTypes" :key="t" :label="t" :value="t" />
          </el-select>
        </el-form-item>
        <el-form-item label="全景图片" required>
          <div class="pano-upload">
            <div class="pano-preview">
              <img v-if="spaceDlg.form.panoramaUrl" :src="assetUrl(spaceDlg.form.panoramaUrl)" alt="全景预览" />
              <span v-else>尚未上传全景图</span>
            </div>
            <div class="pano-upload-actions">
              <input type="file" accept="image/jpeg,image/png,image/webp" @change="onPanoramaFile" />
              <p class="muted small" style="margin:6px 0 0">建议上传 2:1 等距柱状投影全景图（如 2048×1024），不超过 10MB；保存前可多次重新上传。</p>
              <p v-if="spaceDlg.uploading" class="small" style="margin:4px 0 0;color:#2f7d5c">正在上传全景图…</p>
            </div>
          </div>
        </el-form-item>
        <el-row :gutter="10">
          <el-col :span="12">
            <el-form-item label="初始水平角">
              <el-input-number v-model="spaceDlg.form.initYaw" :min="-180" :max="180" :step="5" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="初始俯仰角">
              <el-input-number v-model="spaceDlg.form.initPitch" :min="-90" :max="90" :step="5" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="备注说明">
          <el-input v-model="spaceDlg.form.remark" type="textarea" :rows="2" maxlength="255" placeholder="重点查看内容，如台阶、扶手、杂物堆放等" />
        </el-form-item>
        <el-row :gutter="10">
          <el-col :span="12">
            <el-form-item label="排序">
              <el-input-number v-model="spaceDlg.form.sortNo" :min="0" :max="999" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="状态">
              <el-radio-group v-model="spaceDlg.form.status">
                <el-radio label="启用">启用</el-radio>
                <el-radio label="停用">停用</el-radio>
              </el-radio-group>
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="spaceDlg.visible = false">取消</el-button>
        <el-button type="primary" :loading="spaceDlg.saving" :disabled="spaceDlg.uploading" @click="saveSpace">保存</el-button>
      </template>
    </el-dialog>

    <!-- 全景热点编辑 -->
    <el-dialog v-model="hotspotDlg.visible" :title="hotspotDlg.form.id ? '编辑全景热点' : '新增全景热点'" width="600px" top="6vh">
      <el-form label-width="100px" size="small">
        <el-form-item label="所属点位" required>
          <el-select v-model="hotspotDlg.form.spaceId" style="width:100%">
            <el-option v-for="s in spaces" :key="s.id" :label="s.name" :value="s.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="热点类型" required>
          <el-select v-model="hotspotDlg.form.hotspotType" style="width:200px">
            <el-option v-for="t in hotspotTypes" :key="t" :label="t" :value="t" />
          </el-select>
        </el-form-item>
        <el-form-item label="标题" required>
          <el-input v-model="hotspotDlg.form.title" maxlength="120" placeholder="如：楼道杂物堆放占用消防通道" />
        </el-form-item>
        <el-form-item label="详细说明">
          <el-input v-model="hotspotDlg.form.description" type="textarea" :rows="3" maxlength="500" placeholder="居民点击热点后看到的说明文字" />
        </el-form-item>
        <el-row :gutter="10">
          <el-col :span="12">
            <el-form-item label="水平角度" required>
              <el-input-number v-model="hotspotDlg.form.yaw" :min="-180" :max="180" :step="1" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="俯仰角度" required>
              <el-input-number v-model="hotspotDlg.form.pitch" :min="-90" :max="90" :step="1" />
            </el-form-item>
          </el-col>
        </el-row>
        <p class="muted small" style="margin:-6px 0 12px 100px">角度说明：水平 -180~180，0 为全景图正中，正数向右；俯仰 -90~90，0 为水平视线，正数向上。保存后可在居民端拖动全景核对位置并微调。</p>
        <el-form-item v-if="hotspotDlg.form.hotspotType === '导览'" label="目标点位">
          <el-select v-model="hotspotDlg.form.targetSpaceId" clearable placeholder="点击后前往的点位" style="width:100%">
            <el-option v-for="s in spaces.filter(x => x.id !== hotspotDlg.form.spaceId)" :key="s.id" :label="s.name" :value="s.id" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="hotspotDlg.form.hotspotType === '隐患'" label="隐患等级">
          <el-select v-model="hotspotDlg.form.severity" style="width:200px">
            <el-option label="一般" value="一般" />
            <el-option label="较重" value="较重" />
            <el-option label="严重" value="严重" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态">
          <el-radio-group v-model="hotspotDlg.form.status">
            <el-radio label="启用">启用</el-radio>
            <el-radio label="停用">停用</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="hotspotDlg.visible = false">取消</el-button>
        <el-button type="primary" :loading="hotspotDlg.saving" @click="saveHotspot">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script>
import api, { serverContext } from '../api';

function emptyService() {
  return { id: 0, name: '', category: '日间照料', content: '', duration: '', suitable: '', notice: '', icon: '', sortNo: 10 };
}
function emptyPolicy() {
  return {
    id: 0, title: '', category: '养老补贴', icon: '', ageMin: 60, ageMax: 120, suitableStatuses: '不限',
    summary: '', benefit: '', materials: '', channel: '', notice: '', sortNo: 10, status: '启用'
  };
}
function emptyContact() {
  return { id: 0, name: '', category: '社区服务', phone: '', org: '', serviceArea: '', remark: '', sortNo: 10, status: '启用' };
}
function emptySpace() {
  return {
    id: 0, name: '', building: '', unit: '', floor: '', spaceType: '楼道', panoramaUrl: '',
    initYaw: 0, initPitch: 0, remark: '', sortNo: 10, status: '启用'
  };
}
function emptyHotspot() {
  return {
    id: 0, spaceId: 0, hotspotType: '提示', title: '', description: '', yaw: 0, pitch: 0,
    severity: '一般', targetSpaceId: null, status: '启用'
  };
}
function assetUrl(url) {
  if (!url) { return ''; }
  if (url.indexOf('/uploads/') === 0) { return serverContext + url; }
  return url;
}

export default {
  name: 'NursingAdmin',
  data() {
    return {
      loading: false,
      tab: 'visits',
      center: {},
      visits: [],
      services: [],
      policies: [],
      statusCounts: {},
      counts: {},
      avgRating: 0,
      timeSlots: [],
      serveModes: [],
      serviceCategories: [],
      conditions: [],
      statuses: ['待确认', '已安排', '服务中', '已完成', '已评价', '已取消'],
      statusFilter: '',
      detail: { visible: false, title: '', subtitle: '', items: [] },
      confirmDlg: { visible: false, saving: false, row: null, form: {} },
      startDlg: { visible: false, saving: false, row: null, form: { serviceRecord: '' } },
      completeDlg: { visible: false, saving: false, row: null, form: { serviceSummary: '' } },
      serviceDlg: { visible: false, saving: false, form: emptyService() },
      policyDlg: { visible: false, saving: false, form: emptyPolicy() },
      convenienceTab: 'notices',
      adminNotices: [],
      contacts: [],
      contactCategories: ['社区服务', '医疗健康', '生活服务', '维修开锁', '其他'],
      contactDlg: { visible: false, saving: false, form: emptyContact() },
      spaces: [],
      spaceTypes: ['大厅', '连廊', '楼道', '走廊', '电梯厅', '楼梯口', '广场', '其他'],
      hotspotTypes: ['导览', '隐患', '设施', '提示'],
      spaceDlg: { visible: false, saving: false, uploading: false, form: emptySpace() },
      hotspotDlg: { visible: false, saving: false, form: emptyHotspot() }
    };
  },
  computed: {
    filteredVisits() {
      if (!this.statusFilter) { return this.visits; }
      return this.visits.filter(v => v.status === this.statusFilter);
    }
  },
  watch: {
    tab(val) {
      this.onTabChange(val);
    }
  },
  mounted() {
    this.load();
  },
  methods: {
    isRespiteName(name) {
      return !!name && String(name).indexOf('喘息') >= 0;
    },
    tagType(status) {
      if (status === '待确认') { return 'warning'; }
      if (status === '已安排') { return 'primary'; }
      if (status === '服务中') { return 'success'; }
      if (status === '已完成' || status === '已评价') { return 'success'; }
      return 'info';
    },
    async load() {
      this.loading = true;
      try {
        const res = await api.get('/admin/nursing/overview');
        const d = res.data || {};
        this.center = d.center || {};
        this.visits = d.visits || [];
        this.services = d.services || [];
        this.policies = d.policies || [];
        this.statusCounts = d.statusCounts || {};
        this.counts = d.statusCounts || {};
        this.avgRating = d.avgRating || 0;
        this.timeSlots = d.timeSlots || ['上午 09:00-11:00', '下午 14:30-16:30', '全天 08:30-17:00'];
        this.serveModes = d.serveModes || ['到点服务', '上门服务'];
        this.serviceCategories = d.serviceCategories || ['日间照料', '助浴', '康复护理', '助餐', '陪伴读报', '喘息服务', '其他'];
        this.conditions = d.conditions || ['自理', '半失能', '失能', '术后康复'];
      } catch (e) {
        this.$message.error(e.message || '加载失败');
      } finally {
        this.loading = false;
      }
    },
    openConfirm(row) {
      this.confirmDlg = {
        visible: true,
        saving: false,
        row: row,
        form: {
          serviceDate: row.service_date,
          endDate: row.end_date || '',
          timeSlot: row.time_slot,
          serveMode: row.serve_mode,
          note: '已确认服务安排，中心将按时提供' + (row.serve_mode === '上门服务' ? '上门服务' : '到点服务')
        }
      };
    },
    async submitConfirm() {
      const dlg = this.confirmDlg;
      const f = dlg.form;
      if (!f.serviceDate) { this.$message.warning('请选择服务日期'); return; }
      if (this.isRespiteName(dlg.row.service_name) && !f.endDate) { this.$message.warning('请选择托养结束日期'); return; }
      if (!f.timeSlot) { this.$message.warning('请选择服务时段'); return; }
      if (!f.serveMode) { this.$message.warning('请选择服务方式'); return; }
      dlg.saving = true;
      try {
        const res = await api.post('/admin/nursing/action', {
          action: 'visit/confirm',
          id: dlg.row.id,
          serviceDate: f.serviceDate,
          endDate: f.endDate,
          timeSlot: f.timeSlot,
          serveMode: f.serveMode,
          note: f.note
        });
        this.$message.success(res.msg || '已确认安排');
        dlg.visible = false;
        await this.load();
      } catch (e) {
        this.$message.error(e.message || '操作失败');
      } finally {
        dlg.saving = false;
      }
    },
    openStart(row) {
      this.startDlg = {
        visible: true,
        saving: false,
        row: row,
        form: { serviceRecord: '中心已签到，开始' + (row.serve_mode || '到点服务') }
      };
    },
    async submitStart() {
      const dlg = this.startDlg;
      if (!dlg.form.serviceRecord.trim()) { this.$message.warning('请填写签到记录'); return; }
      dlg.saving = true;
      try {
        const res = await api.post('/admin/nursing/action', {
          action: 'visit/start', id: dlg.row.id, serviceRecord: dlg.form.serviceRecord.trim()
        });
        this.$message.success(res.msg || '已签到并开始服务');
        dlg.visible = false;
        await this.load();
      } catch (e) {
        this.$message.error(e.message || '操作失败');
      } finally {
        dlg.saving = false;
      }
    },
    openComplete(row) {
      this.completeDlg = {
        visible: true,
        saving: false,
        row: row,
        form: { serviceSummary: '' }
      };
    },
    async submitComplete() {
      const dlg = this.completeDlg;
      if (!dlg.form.serviceSummary.trim()) { this.$message.warning('请填写服务小结'); return; }
      dlg.saving = true;
      try {
        const res = await api.post('/admin/nursing/action', {
          action: 'visit/complete', id: dlg.row.id, serviceSummary: dlg.form.serviceSummary.trim()
        });
        this.$message.success(res.msg || '服务已完成，等待家属评价');
        dlg.visible = false;
        await this.load();
      } catch (e) {
        this.$message.error(e.message || '操作失败');
      } finally {
        dlg.saving = false;
      }
    },
    async cancelVisit(row) {
      try {
        await this.$confirm('确认取消 ' + row.elderly_name + ' 的「' + row.service_name + '」预约？', '取消预约', { type: 'warning' });
      } catch (e) { return; }
      try {
        const res = await api.post('/admin/nursing/action', {
          action: 'visit/cancel', id: row.id, note: '管理员已取消预约'
        });
        this.$message.success(res.msg || '预约已取消');
        await this.load();
      } catch (e) {
        this.$message.error(e.message || '取消失败');
      }
    },
    buildTimeline(v) {
      const items = [];
      const lines = [
        '服务项目：' + (v.service_name || '—') + ' · ' + (v.serve_mode || '—'),
        '服务时间：' + (v.service_date || '—') + (v.end_date ? ' 至 ' + v.end_date : '') + ' ' + (v.time_slot || ''),
        '老人：' + (v.elderly_name || '—') + ' · 联系人：' + (v.contact_name || '—') + '（' + (v.contact_phone || '—') + '）'
      ];
      if (v.note) { lines.push('备注：' + v.note); }
      items.push({ time: v.created_at || '—', type: 'primary', title: '家属提交预约（待确认）', lines: lines });
      if (v.confirmed_at) {
        items.push({
          time: v.confirmed_at,
          type: 'primary',
          title: '管理员确认安排（已安排）',
          lines: [
            '确认说明：' + (v.review_note || '—'),
            '确认人：' + (v.reviewed_by || '—'),
            '安排方式：' + (v.serve_mode || '—') + ' · ' + (v.service_date || '') + (v.end_date ? ' 至 ' + v.end_date : '') + ' ' + (v.time_slot || '')
          ]
        });
      }
      if (v.visited_at) {
        items.push({
          time: v.visited_at,
          type: 'success',
          title: '中心执行 · 签到（服务中）',
          lines: ['签到记录：' + (v.service_record || '—')]
        });
      }
      if (v.completed_at) {
        items.push({
          time: v.completed_at,
          type: 'success',
          title: '中心完成服务（已完成）',
          lines: ['服务小结：' + (v.service_summary || '—'), '完成人：' + (v.completed_by || '—')]
        });
      }
      if (v.evaluated_at) {
        items.push({
          time: v.evaluated_at,
          type: 'success',
          title: '家属评价（已评价）',
          lines: ['评分：' + '★'.repeat(v.rating || 0) + '（' + (v.rating || 0) + ' 星）', '评价内容：' + (v.evaluate || '—')]
        });
      }
      if (v.status === '已取消') {
        items.push({
          time: v.confirmed_at || v.created_at || '—',
          type: 'info',
          title: '预约已取消',
          lines: ['取消说明：' + (v.review_note || '—'), '操作人：' + (v.reviewed_by || '—')]
        });
      }
      return items;
    },
    showTimeline(row) {
      this.detail = {
        visible: true,
        title: '服务预约时间线 · ' + (row.elderly_name || '') + ' · #' + row.id,
        subtitle: '家属预约 → 管理员确认 → 中心签到执行 → 服务小结 → 家属评价 → 写入老人档案',
        items: this.buildTimeline(row)
      };
    },
    openService(row) {
      this.serviceDlg = {
        visible: true,
        saving: false,
        form: row
          ? { id: row.id, name: row.name || '', category: row.category || '日间照料', content: row.content || '',
              duration: row.duration || '', suitable: row.suitable || '', notice: row.notice || '',
              icon: row.icon || '', sortNo: row.sort_no || 10 }
          : emptyService()
      };
    },
    async saveService() {
      const dlg = this.serviceDlg;
      const f = dlg.form;
      if (!f.name || !f.name.trim()) { this.$message.warning('请填写服务名称'); return; }
      if (!f.content || !f.content.trim()) { this.$message.warning('请填写服务内容'); return; }
      if (!f.duration || !f.duration.trim()) { this.$message.warning('请填写服务时长'); return; }
      if (!f.suitable || !f.suitable.trim()) { this.$message.warning('请填写适合人群'); return; }
      if (!f.notice || !f.notice.trim()) { this.$message.warning('请填写注意事项'); return; }
      dlg.saving = true;
      try {
        const res = await api.post('/admin/nursing/action', {
          action: 'service/save', id: f.id, category: f.category, name: f.name.trim(), content: f.content.trim(),
          duration: f.duration.trim(), suitable: f.suitable.trim(), notice: f.notice.trim(), icon: f.icon.trim(), sortNo: f.sortNo
        });
        this.$message.success(res.msg || '服务项目已保存');
        dlg.visible = false;
        await this.load();
      } catch (e) {
        this.$message.error(e.message || '保存失败');
      } finally {
        dlg.saving = false;
      }
    },
    async deleteService(row) {
      try {
        await this.$confirm('确认删除服务项目「' + row.name + '」？已有预约记录不受影响。', '删除服务项目', { type: 'warning' });
      } catch (e) { return; }
      try {
        const res = await api.post('/admin/nursing/action', { action: 'service/delete', id: row.id });
        this.$message.success(res.msg || '已删除');
        await this.load();
      } catch (e) {
        this.$message.error(e.message || '删除失败');
      }
    },
    openPolicy(row) {
      this.policyDlg = {
        visible: true,
        saving: false,
        form: row
          ? {
              id: row.id, title: row.title || '', category: row.category || '养老补贴', icon: row.icon || '',
              ageMin: row.age_min || 60, ageMax: row.age_max || 120,
              suitableStatuses: row.suitable_statuses || '不限', summary: row.summary || '',
              benefit: row.benefit || '', materials: row.materials || '', channel: row.channel || '',
              notice: row.notice || '', sortNo: row.sort_no || 10, status: row.status || '启用'
            }
          : emptyPolicy()
      };
    },
    async savePolicy() {
      const dlg = this.policyDlg;
      const f = dlg.form;
      if (!f.title || !f.title.trim()) { this.$message.warning('请填写政策名称'); return; }
      if (!f.summary || !f.summary.trim() || !f.benefit || !f.benefit.trim()
          || !f.materials || !f.materials.trim() || !f.channel || !f.channel.trim()) {
        this.$message.warning('请完整填写政策简介、待遇标准、所需材料与办理渠道');
        return;
      }
      dlg.saving = true;
      try {
        const res = await api.post('/admin/nursing/action', {
          action: 'policy/save', id: f.id, title: f.title.trim(), category: f.category,
          icon: f.icon, ageMin: f.ageMin, ageMax: f.ageMax, suitableStatuses: f.suitableStatuses,
          summary: f.summary.trim(), benefit: f.benefit.trim(), materials: f.materials.trim(),
          channel: f.channel.trim(), notice: f.notice, sortNo: f.sortNo, status: f.status
        });
        this.$message.success(res.msg || '政策已保存');
        dlg.visible = false;
        await this.load();
      } catch (e) {
        this.$message.error(e.message || '保存失败');
      } finally {
        dlg.saving = false;
      }
    },
    async deletePolicy(row) {
      try {
        await this.$confirm('确认删除政策「' + row.title + '」？', '删除政策', { type: 'warning' });
      } catch (e) { return; }
      try {
        const res = await api.post('/admin/nursing/action', { action: 'policy/delete', id: row.id });
        this.$message.success(res.msg || '已删除');
        await this.load();
      } catch (e) {
        this.$message.error(e.message || '删除失败');
      }
    },
    onTabChange(val) {
      if (val === 'convenience') {
        this.loadNoticesAdmin();
        this.loadContacts();
      } else if (val === 'space') {
        this.loadSpaces();
      }
    },
    goNotices(row) {
      if (row && row.id) {
        this.$router.push({ path: '/notices', query: { edit: String(row.id) } });
      } else {
        this.$router.push({ path: '/notices' });
      }
    },
    async loadNoticesAdmin() {
      try {
        const res = await api.get('/admin/notices');
        this.adminNotices = res.data || [];
      } catch (e) {
        this.$message.error(e.message || '公告加载失败');
      }
    },
    async loadContacts() {
      try {
        const res = await api.get('/admin/convenience/contacts');
        this.contacts = res.data || [];
      } catch (e) {
        this.$message.error(e.message || '便民电话加载失败');
      }
    },
    openContact(row) {
      this.contactDlg = {
        visible: true,
        saving: false,
        form: row
          ? {
              id: row.id, name: row.name || '', category: row.category || '社区服务', phone: row.phone || '',
              org: row.org || '', serviceArea: row.service_area || '', remark: row.remark || '',
              sortNo: row.sort_no === null || row.sort_no === undefined ? 10 : Number(row.sort_no),
              status: row.status || '启用'
            }
          : emptyContact()
      };
    },
    async saveContact() {
      const dlg = this.contactDlg;
      const f = dlg.form;
      if (!String(f.name || '').trim()) { this.$message.warning('请填写电话名称'); return; }
      if (!String(f.phone || '').trim()) { this.$message.warning('请填写电话号码'); return; }
      if (!/^[0-9+\-() ]{3,30}$/.test(String(f.phone).trim())) { this.$message.warning('电话号码格式不正确'); return; }
      dlg.saving = true;
      try {
        const payload = {
          name: String(f.name).trim(), category: f.category, phone: String(f.phone).trim(),
          org: String(f.org || '').trim(), serviceArea: String(f.serviceArea || '').trim(),
          remark: String(f.remark || '').trim(), sortNo: Number(f.sortNo) || 0, status: f.status
        };
        const res = f.id
          ? await api.put('/admin/convenience/contacts', { id: f.id, ...payload })
          : await api.post('/admin/convenience/contacts', payload);
        this.$message.success(res.msg || '已保存');
        dlg.visible = false;
        await this.loadContacts();
      } catch (e) {
        this.$message.error(e.message || '保存失败');
      } finally {
        dlg.saving = false;
      }
    },
    async deleteContact(row) {
      try {
        await this.$confirm('确认删除便民电话「' + row.name + '」？', '删除便民电话', { type: 'warning' });
      } catch (e) { return; }
      try {
        const res = await api.del('/admin/convenience/contacts', { id: row.id });
        this.$message.success(res.msg || '已删除');
        await this.loadContacts();
      } catch (e) {
        this.$message.error(e.message || '删除失败');
      }
    },
    async loadSpaces() {
      try {
        const res = await api.get('/admin/public-space');
        const d = res.data || {};
        this.spaces = d.spaces || [];
      } catch (e) {
        this.$message.error(e.message || '公共空间加载失败');
      }
    },
    spaceName(id) {
      if (!id) { return '—'; }
      const s = this.spaces.find(x => String(x.id) === String(id));
      return s ? s.name : '#' + id;
    },
    hotspotTag(type) {
      if (type === '隐患') { return 'danger'; }
      if (type === '导览') { return 'success'; }
      if (type === '设施') { return 'primary'; }
      return 'warning';
    },
    openSpace(row) {
      this.spaceDlg = {
        visible: true,
        saving: false,
        uploading: false,
        form: row
          ? {
              id: row.id, name: row.name || '', building: row.building || '', unit: row.unit || '',
              floor: row.floor || '', spaceType: row.space_type || '楼道', panoramaUrl: row.panorama_url || '',
              initYaw: Number(row.init_yaw) || 0, initPitch: Number(row.init_pitch) || 0,
              remark: row.remark || '', sortNo: row.sort_no === null || row.sort_no === undefined ? 10 : Number(row.sort_no),
              status: row.status || '启用'
            }
          : emptySpace()
      };
    },
    async onPanoramaFile(e) {
      const input = e.target;
      const file = input.files && input.files[0];
      if (!file) { return; }
      if (!/^image\//.test(file.type)) {
        this.$message.warning('请选择图片文件（jpg/png/webp）');
        input.value = '';
        return;
      }
      if (file.size > 10 * 1024 * 1024) {
        this.$message.warning('全景图不能超过 10MB');
        input.value = '';
        return;
      }
      const fd = new FormData();
      fd.append('file', file);
      this.spaceDlg.uploading = true;
      try {
        const res = await api.upload('/upload', fd);
        const url = res.data && res.data.url;
        if (!url) { throw new Error(res.msg || '上传失败'); }
        this.spaceDlg.form.panoramaUrl = url;
        this.$message.success('全景图已上传');
      } catch (err) {
        this.$message.error(err.message || '全景图上传失败');
      } finally {
        this.spaceDlg.uploading = false;
        input.value = '';
      }
    },
    async saveSpace() {
      const dlg = this.spaceDlg;
      const f = dlg.form;
      if (!String(f.name || '').trim()) { this.$message.warning('请填写点位名称'); return; }
      if (!f.panoramaUrl) { this.$message.warning('请先上传全景图片'); return; }
      dlg.saving = true;
      try {
        const res = await api.post('/admin/public-space', {
          action: 'saveSpace', id: f.id, name: String(f.name).trim(), building: String(f.building || '').trim(),
          unit: String(f.unit || '').trim(), floor: String(f.floor || '').trim(), spaceType: f.spaceType,
          panoramaUrl: f.panoramaUrl, initYaw: Number(f.initYaw) || 0, initPitch: Number(f.initPitch) || 0,
          remark: String(f.remark || '').trim(), sortNo: Number(f.sortNo) || 0, status: f.status
        });
        this.$message.success(res.msg || '点位已保存');
        dlg.visible = false;
        await this.loadSpaces();
      } catch (e) {
        this.$message.error(e.message || '保存失败');
      } finally {
        dlg.saving = false;
      }
    },
    async deleteSpace(row) {
      try {
        await this.$confirm('确认删除点位「' + row.name + '」？该点位下的所有热点也会一并删除。', '删除点位', { type: 'warning' });
      } catch (e) { return; }
      try {
        const res = await api.post('/admin/public-space', { action: 'deleteSpace', id: row.id });
        this.$message.success(res.msg || '已删除');
        await this.loadSpaces();
      } catch (e) {
        this.$message.error(e.message || '删除失败');
      }
    },
    openHotspot(row, space) {
      const sp = space || this.spaces.find(s => String(s.id) === String(row && row.space_id));
      this.hotspotDlg = {
        visible: true,
        saving: false,
        form: row
          ? {
              id: row.id, spaceId: row.space_id, hotspotType: row.hotspot_type || '提示', title: row.title || '',
              description: row.description || '', yaw: Number(row.yaw) || 0, pitch: Number(row.pitch) || 0,
              severity: row.severity || '一般', targetSpaceId: row.target_space_id ? Number(row.target_space_id) : null,
              status: row.status || '启用'
            }
          : { ...emptyHotspot(), spaceId: sp ? sp.id : 0 }
      };
    },
    async saveHotspot() {
      const dlg = this.hotspotDlg;
      const f = dlg.form;
      if (!f.spaceId) { this.$message.warning('请选择所属点位'); return; }
      if (!String(f.title || '').trim()) { this.$message.warning('请填写热点标题'); return; }
      dlg.saving = true;
      try {
        const res = await api.post('/admin/public-space', {
          action: 'saveHotspot', id: f.id, spaceId: f.spaceId, hotspotType: f.hotspotType,
          title: String(f.title).trim(), description: String(f.description || '').trim(),
          yaw: Number(f.yaw) || 0, pitch: Number(f.pitch) || 0, severity: f.severity,
          targetSpaceId: f.hotspotType === '导览' && f.targetSpaceId ? f.targetSpaceId : null,
          status: f.status
        });
        this.$message.success(res.msg || '热点已保存');
        dlg.visible = false;
        await this.loadSpaces();
      } catch (e) {
        this.$message.error(e.message || '保存失败');
      } finally {
        dlg.saving = false;
      }
    },
    async deleteHotspot(row) {
      try {
        await this.$confirm('确认删除热点「' + row.title + '」？', '删除热点', { type: 'warning' });
      } catch (e) { return; }
      try {
        const res = await api.post('/admin/public-space', { action: 'deleteHotspot', id: row.id });
        this.$message.success(res.msg || '已删除');
        await this.loadSpaces();
      } catch (e) {
        this.$message.error(e.message || '删除失败');
      }
    }
  }
};
</script>

<style scoped>
.center-card { padding: 14px 16px; margin-bottom: 14px; border-left: 4px solid #4f8f70; background: #fbfdfb; }
.center-main { display: flex; flex-wrap: wrap; gap: 10px; align-items: baseline; }
.center-main strong { font-size: 16px; color: #244b39; }
.center-main span { font-size: 13px; color: #4d7962; }
.center-meta { display: flex; flex-wrap: wrap; gap: 6px 18px; margin-top: 6px; font-size: 12.5px; color: #6a7b70; }
.unify-tip { color: #9a6b2c; font-weight: 600; }
.center-intro { margin: 8px 0 0; font-size: 12.5px; line-height: 1.65; color: #6d7e74; }
.stat-row { display: grid; grid-template-columns: repeat(auto-fit, minmax(130px, 1fr)); gap: 10px; margin-bottom: 14px; }
.stat-card { padding: 11px 13px; border-radius: 10px; background: #fff; border: 1px solid #e8efea; display: flex; flex-direction: column; gap: 2px; }
.stat-card strong { font-size: 22px; color: #2d4c3d; line-height: 1.2; }
.stat-card span { font-size: 13px; color: #516458; font-weight: 600; }
.stat-card small { font-size: 11.5px; color: #8c9a92; }
.toolbar { display: flex; flex-wrap: wrap; justify-content: space-between; align-items: center; gap: 10px; margin-bottom: 10px; }
.trace-mini { font-size: 12px; line-height: 1.6; color: #5f7066; }
.trace-mini b { color: #3a6650; }
.trace-mini.eval { color: #8d6a2c; }
.muted { color: #89978f; }
.small { font-size: 11.5px; }
.empty-tip { padding: 14px 0; text-align: center; color: #8b9a92; font-size: 13px; }
.dlg-head { margin-bottom: 12px; padding: 8px 10px; border-radius: 8px; background: #f5faf7; font-size: 13px; color: #3d5e4b; }
.tl-sub { margin-bottom: 14px; padding: 8px 10px; border-radius: 6px; background: #f5faf7; font-size: 12.5px; color: #4f6b5f; }
.tl-title { margin-bottom: 3px; font-size: 13.5px; font-weight: 700; color: #31493d; }
.tl-line { font-size: 12.5px; line-height: 1.7; color: #64756b; }
.space-card { margin-bottom: 14px; padding: 13px 15px; border: 1px solid #e1ebe5; border-radius: 11px; background: #fff; }
.space-head { display: flex; flex-wrap: wrap; align-items: flex-start; gap: 13px; }
.space-thumb {
  flex: 0 0 auto; width: 128px; height: 72px; border-radius: 9px; overflow: hidden; background: #eef4f0;
  display: flex; align-items: center; justify-content: center; color: #93a39a; font-size: 12px;
}
.space-thumb img { width: 100%; height: 100%; object-fit: cover; display: block; }
.space-meta { flex: 1 1 280px; min-width: 0; display: flex; flex-direction: column; gap: 4px; }
.space-title { display: flex; flex-wrap: wrap; align-items: center; gap: 7px; }
.space-title strong { font-size: 15px; color: #254634; }
.space-actions { display: flex; flex-wrap: wrap; gap: 8px; align-items: center; }
.pano-upload { display: flex; flex-wrap: wrap; gap: 12px; align-items: flex-start; width: 100%; }
.pano-preview {
  width: 210px; height: 105px; border-radius: 9px; overflow: hidden; border: 1px dashed #cfdfd5;
  background: #f6faf8; display: flex; align-items: center; justify-content: center; color: #93a39a; font-size: 12px;
}
.pano-preview img { width: 100%; height: 100%; object-fit: cover; display: block; }
.pano-upload-actions { flex: 1 1 220px; min-width: 0; font-size: 12.5px; }
</style>
