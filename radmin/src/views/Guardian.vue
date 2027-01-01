<template>
  <div class="page">
    <h2 class="page-title">AI 平安守护（外呼 → 两级判定 → 两条响应路径 → 事件闭环）</h2>

    <div v-if="safeAlerts.length" class="card safe-alert-card">
      <div class="safe-alert-head">
        <strong>报平安提醒：以下老人今天已报平安，但仍有未处理事件 / 急救工单</strong>
        <span class="muted">系统不会自动消警，请核实后人工点击确认关闭</span>
      </div>
      <div v-for="a in safeAlerts" :key="a.elderlyId" class="safe-alert-elder">
        <div class="safe-alert-info">
          <strong>{{ a.elderlyName }}</strong>
          <span class="muted">{{ a.address || '地址未登记' }}</span>
          <span class="safe-alert-report">
            今日报平安：{{ a.reportText || '语音报平安' }}（AI 判定：<b>{{ a.judgedStatus }}</b>，{{ fmtTime(a.reportTime) }}）
          </span>
          <span class="muted">{{ a.message }}</span>
        </div>
        <div class="safe-alert-items">
          <div v-for="ev in a.openEvents" :key="'ev' + ev.id" class="safe-alert-item">
            <span>异常事件 #{{ ev.id }} · L{{ ev.level }} {{ ev.path }}链 · {{ ev.status }} · {{ ev.triggerCondition }}</span>
            <el-button size="small" type="warning" plain @click="confirmCloseEvent(a, ev)">确认关闭事件</el-button>
          </div>
          <div v-for="tk in a.openTickets" :key="'tk' + tk.id" class="safe-alert-item">
            <span>急救工单 #{{ tk.id }} · {{ tk.status }} · {{ tk.triggerDesc }}</span>
            <el-button size="small" type="danger" plain @click="confirmCloseTicket(a, tk)">确认关闭工单</el-button>
          </div>
        </div>
      </div>
    </div>

    <div class="card guardian-tabs-card">
      <el-tabs v-model="tab">
        <el-tab-pane :label="'外呼记录 (' + callsTotal + ')'" name="calls">
          <div class="guardian-filter">
            <el-select v-model="callQuery.days" size="small" style="width:120px" @change="onCallFilterChange">
              <el-option label="全部时间" :value="0" />
              <el-option label="最近 7 天" :value="7" />
              <el-option label="最近 30 天" :value="30" />
              <el-option label="最近 90 天" :value="90" />
            </el-select>
            <el-select v-model="callQuery.status" size="small" placeholder="全部判定" clearable style="width:120px" @change="onCallFilterChange">
              <el-option v-for="s in callStatusOptions" :key="s" :label="s" :value="s" />
            </el-select>
            <el-button size="small" @click="resetCallFilter">重置</el-button>
            <span class="muted">共 {{ callsTotal }} 条</span>
          </div>
          <div class="table-toolbar">
            <div class="flex">
              <span class="muted">每日 09:00 定时分批外呼（MockCallGateway，可切换真实平台）</span>
        </div>
        <div class="flex">
          <el-button type="primary" @click="trigger()">触发全量外呼（分批错峰）</el-button>
          <el-button @click="loadCalls">刷新外呼记录</el-button>
          <el-button type="warning" plain @click="sweep">手动超时升级扫描</el-button>
        </div>
      </div>
      <el-table :data="calls" size="small" stripe>
        <el-table-column prop="id" label="ID" width="70" />
        <el-table-column prop="callNo" label="流水号" width="180" class-name="tag-chain" />
        <el-table-column prop="elderlyName" label="老人" width="90" />
        <el-table-column prop="attempt" label="第几次" width="80" />
        <el-table-column prop="answerType" label="接通方式" width="90" />
        <el-table-column prop="asrText" label="语音转写" />
        <el-table-column label="按键" width="70">
          <template #default="{ row }">{{ row.dtmfKey || '-' }}</template>
        </el-table-column>
        <el-table-column label="判定" width="90">
          <template #default="{ row }">
            <el-tag v-if="row.judgedStatus==='待判定'" type="info">待判定</el-tag>
            <el-tag v-else-if="row.judgedStatus==='紧急'" type="danger">{{ row.judgedStatus }}</el-tag>
            <el-tag v-else-if="row.judgedStatus==='关注'" type="warning">{{ row.judgedStatus }}</el-tag>
            <el-tag v-else-if="row.judgedStatus==='无回应'" type="primary">{{ row.judgedStatus }}</el-tag>
            <el-tag v-else type="success">{{ row.judgedStatus }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="模拟外呼结果" min-width="420">
          <template #default="{ row }">
            <div class="flex" v-if="row.judgedStatus==='待判定'">
              <el-button size="small" @click="simulate(row.id,'未接')">未接</el-button>
              <el-button size="small" type="success" @click="simulate(row.id,'按键','1')">按1 没事</el-button>
              <el-button size="small" type="danger" @click="simulate(row.id,'按键','2')">按2 求助</el-button>
              <el-button size="small" @click="simulate(row.id,'语音',null,'今天挺好的，饭也吃了')">语音正常</el-button>
              <el-button size="small" type="warning" @click="simulate(row.id,'语音',null,'我有点头晕难受')">语音不适</el-button>
              <el-button size="small" type="danger" @click="simulate(row.id,'语音',null,'我摔倒了起不来')">高危词</el-button>
            </div>
            <span v-else class="muted">已判定</span>
          </template>
        </el-table-column>
      </el-table>
      <div class="guardian-pager">
        <el-pagination
          v-model:current-page="callPage"
          v-model:page-size="callPageSize"
          :total="callsTotal"
          :page-sizes="[10, 20, 50, 100]"
          layout="total, sizes, prev, pager, next, jumper"
          size="small"
          background
          @current-change="onCallPageChange"
          @size-change="onCallSizeChange"
        />
      </div>
        </el-tab-pane>

        <el-tab-pane :label="'响应事件 (' + eventsTotal + ')'" name="events">
      <div class="guardian-filter">
        <el-select v-model="eventQuery.days" size="small" style="width:120px" @change="onEventFilterChange">
          <el-option label="全部时间" :value="0" />
          <el-option label="最近 7 天" :value="7" />
          <el-option label="最近 30 天" :value="30" />
          <el-option label="最近 90 天" :value="90" />
        </el-select>
        <el-select v-model="eventQuery.status" size="small" placeholder="全部状态" clearable style="width:120px" @change="onEventFilterChange">
          <el-option v-for="s in eventStatusOptions" :key="s" :label="s" :value="s" />
        </el-select>
        <el-select v-model="eventQuery.path" size="small" placeholder="全部链路" clearable style="width:110px" @change="onEventFilterChange">
          <el-option label="A 链" value="A" />
          <el-option label="B 链" value="B" />
        </el-select>
        <el-button size="small" @click="resetEventFilter">重置</el-button>
        <span class="muted">共 {{ eventsTotal }} 条</span>
      </div>
      <div class="table-toolbar">
        <h3 style="margin:0">响应事件链路（chain_id + parent_event_id）</h3>
        <el-button size="small" @click="loadEvents">刷新事件</el-button>
      </div>
      <el-table :data="events" size="small" stripe>
        <el-table-column prop="chainId" label="链路 ID" width="170" class-name="tag-chain" />
        <el-table-column prop="id" label="事件ID" width="80" />
        <el-table-column label="级别" width="80">
          <template #default="{ row }">L{{ row.level }} {{ row.path }}链</template>
        </el-table-column>
        <el-table-column prop="elderlyName" label="老人" width="90" />
        <el-table-column prop="triggerCondition" label="触发条件" min-width="180" />
        <el-table-column prop="targetType" label="对象" width="80" />
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="statusType(row.status)">{{ row.status }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="deadline" label="回执期限" width="150" />
        <el-table-column prop="handleResult" label="处理结果" min-width="180" />
        <el-table-column label="操作" width="270">
          <template #default="{ row }">
            <el-button size="small" type="primary" :disabled="row.status!=='待回执'"
                       @click="confirm(row)">确认安全</el-button>
            <el-button size="small" type="warning" :disabled="row.status!=='待回执'"
                       @click="upgrade(row)">手动升级</el-button>
            <el-button size="small" plain @click="showEventTimeline(row)">时间线</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div class="guardian-pager">
        <el-pagination
          v-model:current-page="eventPage"
          v-model:page-size="eventPageSize"
          :total="eventsTotal"
          :page-sizes="[10, 20, 50, 100]"
          layout="total, sizes, prev, pager, next, jumper"
          size="small"
          background
          @current-change="onEventPageChange"
          @size-change="onEventSizeChange"
        />
      </div>
        </el-tab-pane>

        <el-tab-pane :label="'急救工单 (' + ticketsTotal + ')'" name="tickets">
      <div class="guardian-filter">
        <el-select v-model="ticketQuery.days" size="small" style="width:120px" @change="onTicketFilterChange">
          <el-option label="全部时间" :value="0" />
          <el-option label="最近 7 天" :value="7" />
          <el-option label="最近 30 天" :value="30" />
          <el-option label="最近 90 天" :value="90" />
        </el-select>
        <el-select v-model="ticketQuery.status" size="small" placeholder="全部状态" clearable style="width:120px" @change="onTicketFilterChange">
          <el-option v-for="s in ticketStatusOptions" :key="s" :label="s" :value="s" />
        </el-select>
        <el-button size="small" @click="resetTicketFilter">重置</el-button>
        <span class="muted">共 {{ ticketsTotal }} 条</span>
      </div>
      <div class="table-toolbar">
        <h3 style="margin:0">急救工单（路径 B · 系统不自动拨打 120 · 管理员统一核实决策）</h3>
        <el-button size="small" @click="loadTickets">刷新工单</el-button>
      </div>
      <el-table :data="tickets" size="small" stripe>
        <el-table-column prop="id" label="ID" width="60" />
        <el-table-column prop="elderlyName" label="老人" width="85" />
        <el-table-column prop="address" label="地址" min-width="150" />
        <el-table-column prop="triggerDesc" label="触发原因" min-width="170" />
        <el-table-column label="求救时间" width="140">
          <template #default="{ row }">{{ fmtTime(row.createdAt) }}</template>
        </el-table-column>
        <el-table-column label="核实情况（管理员回填）" width="210">
          <template #default="{ row }">
            <div class="verify-cell">
              <span>管理员：{{ row.gridVerify || '待核实' }}</span>
              <span v-if="row.gridVerifyTime" class="muted">{{ fmtTime(row.gridVerifyTime) }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="决策（二选一）" width="170">
          <template #default="{ row }">
            <div class="verify-cell">
              <span>{{ row.decision || '未决策' }}</span>
              <span v-if="row.decisionBy" class="muted">{{ row.decisionBy }} · {{ row.decisionMethod }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="误报撤销留痕（不删记录）" width="230">
          <template #default="{ row }">
            <div v-if="row.revoked" class="verify-cell">
              <span>管理员复核撤销：{{ row.revokeReason }}</span>
              <span class="muted">{{ row.revokeBy }} · {{ fmtTime(row.revokeTime) }}</span>
              <span v-if="row.revokeRequestBy" class="muted">
                现场申请：{{ row.revokeRequestBy }} · {{ fmtTime(row.revokeRequestTime) }}（{{ row.revokeRequestReason }}）
              </span>
            </div>
            <div v-else-if="row.revokeRequestBy" class="verify-cell">
              <span>待管理员复核：{{ row.revokeRequestReason }}</span>
              <span class="muted">{{ row.revokeRequestBy }} · {{ fmtTime(row.revokeRequestTime) }}</span>
            </div>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag size="small" :type="row.status === '未闭环' ? 'danger' : (row.status === '已撤销' ? 'info' : 'success')">
              {{ row.status }}
            </el-tag>
            <div v-if="row.escalateLevel > 0" class="muted" style="font-size:12px">
              {{ row.escalateLevel === 1 ? '核实超时已升级' : '决策超时已催办' }}
            </div>
          </template>
        </el-table-column>
        <el-table-column label="时间线" width="86">
          <template #default="{ row }">
            <el-button size="small" type="primary" plain @click="showTicketTimeline(row)">查看</el-button>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="250">
          <template #default="{ row }">
            <template v-if="row.status === '未闭环'">
              <el-input v-model="row._verify" size="small" placeholder="管理员核实结果" style="margin-bottom:4px" />
              <div class="op-row">
                <el-button size="small" @click="verifyTicket(row)">回填管理员核实</el-button>
                <template v-if="canDecide(row)">
                  <el-button size="small" type="danger" :disabled="!adminVerified(row)" @click="decide(row, '已送医')">决策·已送医</el-button>
                  <el-button size="small" type="success" :disabled="!adminVerified(row)" @click="decide(row, '无需送医')">决策·无需送医</el-button>
                </template>
                <span v-else class="muted" style="font-size:12px;line-height:28px">工单已闭环</span>
              </div>
              <div v-if="!adminVerified(row)" class="muted" style="font-size:12px;margin-top:4px">请先回填管理员核实结果，再做出送医决策</div>
            </template>
            <template v-if="row.status !== '已撤销'">
              <el-input v-model="row._reason" size="small"
                        :placeholder="isGrid ? '现场核实情况与撤销原因（必填）' : '管理员复核意见（必填，留痕）'" style="margin-top:4px" />
              <div class="op-row" style="margin-top:4px">
                <el-button v-if="isGrid && !row.revokeRequestBy" size="small" type="warning" @click="requestRevoke(row)">
                  现场核实申请撤销
                </el-button>
                <el-button v-if="isAdmin" size="small" type="warning" @click="revoke(row)">
                  {{ row.revokeRequestBy ? '复核并撤销' : '撤销误报' }}
                </el-button>
                <span v-if="isGrid && row.revokeRequestBy" class="muted" style="font-size:12px;line-height:28px">已申请，待管理员复核</span>
              </div>
              <div v-if="isGrid && !row.revokeRequestBy" class="muted" style="font-size:12px;margin-top:2px">
                现场核实为误报后提交申请，管理员复核后才生效
              </div>
            </template>
          </template>
        </el-table-column>
      </el-table>
      <div class="guardian-pager">
        <el-pagination
          v-model:current-page="ticketPage"
          v-model:page-size="ticketPageSize"
          :total="ticketsTotal"
          :page-sizes="[10, 20, 50, 100]"
          layout="total, sizes, prev, pager, next, jumper"
          size="small"
          background
          @current-change="onTicketPageChange"
          @size-change="onTicketSizeChange"
        />
      </div>
        </el-tab-pane>

        <el-tab-pane :label="'跌倒检测 (' + fallTotal + ')'" name="fall">
      <div class="guardian-filter">
        <el-select v-model="fallQuery.days" size="small" style="width:120px" @change="onFallFilterChange">
          <el-option label="全部时间" :value="0" />
          <el-option label="最近 7 天" :value="7" />
          <el-option label="最近 30 天" :value="30" />
          <el-option label="最近 90 天" :value="90" />
        </el-select>
        <el-select v-model="fallQuery.status" size="small" placeholder="全部状态" clearable style="width:120px" @change="onFallFilterChange">
          <el-option v-for="s in fallStatusOptions" :key="s" :label="s" :value="s" />
        </el-select>
        <el-button size="small" @click="resetFallFilter">重置</el-button>
        <span class="muted">共 {{ fallTotal }} 条</span>
      </div>
      <div class="table-toolbar">
        <h3 style="margin:0">AI 跌倒检测（加速度 + 百度云视觉双校验）</h3>
        <div class="flex">
          <span class="muted">每 3 秒轮询新警报</span>
          <el-button size="small" @click="loadFallEvents()">刷新跌倒事件</el-button>
        </div>
      </div>
      <el-table :data="fallEvents" size="small" stripe>
        <el-table-column prop="id" label="ID" width="70" />
        <el-table-column prop="createdAt" label="时间" width="150" />
        <el-table-column prop="elderlyName" label="老人" width="90" />
        <el-table-column prop="address" label="位置（住址）" min-width="160" />
        <el-table-column label="加速度" width="90">
          <template #default="{ row }">
            <el-tag size="small" :type="row.motionFall ? 'danger' : 'info'">
              {{ row.motionFall ? '异常' : '正常' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="视觉判定" width="120">
          <template #default="{ row }">
            {{ row.visionPosture || '—' }}<span v-if="row.visionMock" class="muted">（模拟）</span>
          </template>
        </el-table-column>
        <el-table-column label="核验结果" width="100">
          <template #default="{ row }">
            <el-tag size="small" :type="resultType(row.verifyResult)">{{ row.verifyResult }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="照片" width="90">
          <template #default="{ row }">
            <el-image
              v-if="row.photoUrl"
              :src="photoSrc(row.photoUrl)"
              :preview-src-list="[photoSrc(row.photoUrl)]"
              fit="cover"
              style="width: 52px; height: 38px; border-radius: 4px"
            />
            <span v-else class="muted">无</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag size="small" :type="statusTagType(row.status)">{{ row.status }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="处理" width="120">
          <template #default="{ row }">
            <el-button v-if="!row.handled" size="small" @click="ackFall(row)">标记已处理</el-button>
            <span v-else class="muted">已处理</span>
          </template>
        </el-table-column>
      </el-table>
      <div class="guardian-pager">
        <el-pagination
          v-model:current-page="fallPage"
          v-model:page-size="fallPageSize"
          :total="fallTotal"
          :page-sizes="[10, 20, 50, 100]"
          layout="total, sizes, prev, pager, next, jumper"
          size="small"
          background
          @current-change="onFallPageChange"
          @size-change="onFallSizeChange"
        />
      </div>
        </el-tab-pane>

        <el-tab-pane label="链路与规则" name="rules">
          <details class="chain-card">
            <summary class="chain-summary">
              <span class="chain-summary-title">平安守护全链路架构图</span>
              <span class="chain-summary-steps">四个入口 → 两级判定 → A/B 双链 → 台账闭环</span>
              <span class="chain-summary-tip">点击展开 / 收起</span>
            </summary>
            <div class="chain-body">
              <div class="chain-row">
                <div class="chain-col">
                  <div class="chain-col-title">① 四个入口（统一汇入）</div>
                  <div class="chain-node entry"><strong>每日外呼问安</strong><small>每天 09:00 分批外呼；已报平安免打扰跳过</small></div>
                  <div class="chain-node entry"><strong>语音报平安</strong><small>按住说话 → ASR 转文字 → AI 三档判读</small></div>
                  <div class="chain-node entry"><strong>一键求助</strong><small>HELP- 流水，直通紧急路径 B</small></div>
                  <div class="chain-node entry"><strong>跌倒检测</strong><small>10 秒倒计时可取消 + 加速度/视觉双校验</small></div>
                </div>
                <div class="chain-arrow">→</div>
                <div class="chain-col">
                  <div class="chain-col-title">② 两级判定 · 四档结果</div>
                  <div class="chain-node judge"><strong>第一级：按键 DTMF</strong><small>1 = 我没事；2 = 求助（按键优先于语音）</small></div>
                  <div class="chain-node judge"><strong>第二级：语音语义 / AI 判档</strong><small>高危词→紧急；一般不适→关注；其余→正常；外呼未接→无回应</small></div>
                  <div class="chain-node note">主动报平安只产生 正常 / 关注 / 紧急，不产生“无回应”；“无回应”只属于外呼无人接听</div>
                </div>
                <div class="chain-arrow">→</div>
                <div class="chain-col">
                  <div class="chain-col-title">③ A / B 两条响应链</div>
                  <div class="chain-branch a">
                    <strong>A 链 · 关注 / 无回应</strong>
                    <span>L1 管理员核实 30 分钟 → L2 管理员跟进 30 分钟 → L3 网格员上门 60 分钟（最终兜底：无论是否找到老人均关闭并写明处理结果，不再升级）</span>
                  </div>
                  <div class="chain-branch b">
                    <strong>B 链 · 紧急</strong>
                    <span>生成急救工单 → 管理员核实（10 分钟）→ 送医决策：已送医 / 无需送医 → 误报撤销三层收口：家属/网格员现场申请 → 管理员复核 → 留痕不删记录</span>
                  </div>
                  <div class="chain-node note red">三条红线：不自动拨 120 · 不自动消警 · 不允许代报</div>
                </div>
                <div class="chain-arrow">→</div>
                <div class="chain-col">
                  <div class="chain-col-title">④ 台账闭环</div>
                  <div class="chain-node ledger"><strong>问安台账</strong><small>每次外呼 / 报平安 / 求助的判定结果全量入账</small></div>
                  <div class="chain-node ledger"><strong>日 / 周台账</strong><small>应呼、接通、异常、最高级别、处置完成、未闭环</small></div>
                  <div class="chain-node ledger"><strong>事件 + 工单留痕</strong><small>处理结果、撤销申请与复核人、时间线可追溯</small></div>
                </div>
              </div>
              <div class="chain-foot">优先级补充：跌倒检测 10 秒确认期间，主动报平安操作不生效，避免“一个说摔倒、一个说平安”时误消警。</div>
            </div>
          </details>

          <div class="rules-card">
            <h3 style="margin:0 0 8px">判定与异常边界规则（答辩速查）</h3>
            <div class="rules-grid">
              <div class="rule-item">
                <strong>1. 四档判定边界</strong>
                <p>正常 / 关注 / 无回应 / 紧急。高危词“喘不上气、起不来床、胸口疼”等直接判紧急进 B 链；一般不适“头晕、乏力、有点累”等进关注走 A 链；其余为正常；“无回应”只来自外呼无人接听，主动报平安永不产生无回应。</p>
              </div>
              <div class="rule-item">
                <strong>2. A 链 L3 终止与兜底</strong>
                <p>L1 管理员 30 分钟 → L2 管理员 30 分钟 → L3 网格员上门 60 分钟。L3 是最终兜底：上门后无论是否找到老人，回执或超时都会关闭事件并写明处理结果，不再向上升级，避免事件链无限挂起。</p>
              </div>
              <div class="rule-item">
                <strong>3. 误报撤销三层收口</strong>
                <p>家属或网格员现场核实为误报后提交撤销申请 → 社区管理员复核确认 → 执行撤销并保留申请原因、复核人、时间，工单记录只改状态不物理删除，防止误报升级同时保留证据。</p>
              </div>
              <div class="rule-item">
                <strong>4. 跌倒检测优先于报平安</strong>
                <p>跌倒触发 10 秒倒计时（按“我没事”才取消）期间，主动报平安操作不生效、不会被受理；跌倒检测优先级更高，避免一个信号说摔倒、另一个信号说平安时误消警。</p>
              </div>
            </div>
          </div>
        </el-tab-pane>
      </el-tabs>
    </div>

    <el-dialog v-model="detail.visible" :title="detail.title" width="680px" top="6vh">
      <div v-if="detail.subtitle" class="tl-sub">{{ detail.subtitle }}</div>
      <el-timeline v-if="detail.items.length">
        <el-timeline-item v-for="(it, idx) in detail.items" :key="idx"
                          :timestamp="it.time || '—'" :type="it.type" placement="top">
          <div class="tl-title">{{ it.title }}</div>
          <div v-for="(ln, j) in (it.lines || [])" :key="j" class="tl-line">{{ ln }}</div>
        </el-timeline-item>
      </el-timeline>
      <div v-else class="muted">暂无时间线记录</div>
      <template #footer>
        <el-button @click="detail.visible = false">关闭</el-button>
      </template>
    </el-dialog>

  </div>
</template>

<script>
import api from '../api';
import { store } from '../store';

export default {
  data() {
    return {
      tab: 'calls',
      calls: [],
      callsTotal: 0,
      callQuery: { days: 0, status: '' },
      callPage: 1,
      callPageSize: 10,
      callStatusOptions: ['正常', '关注', '无回应', '紧急', '待判定'],
      events: [],
      eventsTotal: 0,
      eventQuery: { days: 0, status: '', path: '' },
      eventPage: 1,
      eventPageSize: 10,
      eventStatusOptions: ['待通知', '已通知', '待回执', '已关闭', '已升级', '已过期'],
      tickets: [],
      ticketsTotal: 0,
      ticketQuery: { days: 0, status: '' },
      ticketPage: 1,
      ticketPageSize: 10,
      ticketStatusOptions: ['未闭环', '已闭环', '已撤销'],
      fallEvents: [],
      fallTotal: 0,
      fallQuery: { days: 0, status: '' },
      fallPage: 1,
      fallPageSize: 10,
      fallStatusOptions: ['待核实', '已报警', '已排除'],
      fallPoll: null,
      safeAlerts: [],
      safePoll: null,
      lastFallId: 0,
      detail: { visible: false, title: '', subtitle: '', items: [] }
    };
  },
  computed: {
    isAdmin() {
      return store.isRole('ADMIN');
    },
    isGrid() {
      return store.isRole('GRID');
    }
  },
  mounted() {
    this.loadCalls();
    this.loadEvents();
    this.loadTickets();
    this.loadFallEvents(true);
    this.loadSafeAlerts();
    this.fallPoll = setInterval(this.pollFall, 3000);
    this.safePoll = setInterval(this.loadSafeAlerts, 10000);
  },
  beforeUnmount() {
    if (this.fallPoll) {
      clearInterval(this.fallPoll);
      this.fallPoll = null;
    }
    if (this.safePoll) {
      clearInterval(this.safePoll);
      this.safePoll = null;
    }
  },
  methods: {
    photoSrc(u) {
      return u || '';
    },
    resultType(r) {
      if (r === '真摔倒') return 'danger';
      if (r === '待核实') return 'warning';
      if (r === '误报') return 'success';
      return 'info';
    },
    statusTagType(s) {
      if (s === '已报警') return 'danger';
      if (s === '待核实') return 'warning';
      return 'info';
    },
    async loadFallEvents(init) {
      const params = { paged: 1, page: this.fallPage, pageSize: this.fallPageSize };
      if (this.fallQuery.days) params.days = this.fallQuery.days;
      if (this.fallQuery.status) params.status = this.fallQuery.status;
      const res = await api.get('/guardian/fall-events', params);
      const d = res.data || {};
      this.fallEvents = d.list || [];
      this.fallTotal = d.total || 0;
      if (init === true && this.fallEvents.length) {
        this.lastFallId = Math.max.apply(null, this.fallEvents.map((x) => x.id));
      }
      if (!this.fallEvents.length && this.fallTotal > 0 && this.fallPage > 1) {
        this.fallPage = Math.max(1, Math.ceil(this.fallTotal / this.fallPageSize));
        await this.loadFallEvents();
      }
    },
    async pollFall() {
      try {
        const res = await api.get('/guardian/fall-events', { sinceId: this.lastFallId, onlyNew: 1 });
        const list = (res.data || []).slice().sort((a, b) => a.id - b.id);
        if (!list.length) return;
        this.lastFallId = list[list.length - 1].id;
        // 新告警只刷新当前页，避免破坏筛选与分页；醒目弹窗与警报声已由全局 Layout 统一处理
        this.loadFallEvents().catch(() => {});
      } catch (e) {
        // 静默处理，避免轮询失败打断演示
      }
    },
    async ackFall(row) {
      const res = await api.post('/guardian/fall-events', { action: 'ack', id: row.id, result: '管理端已查看' });
      this.$message.success(res.msg);
      row.handled = 1;
      await this.loadFallEvents();
    },
    statusType(s) {
      if (s === '已关闭') return 'success';
      if (s === '已升级') return 'info';
      if (s === '已过期') return 'danger';
      if (s === '待回执') return 'warning';
      return 'primary';
    },
    async trigger() {
      const res = await api.post('/guardian/calls', {});
      const d = res.data || {};
      const skippedNames = (d.skippedNames || []).join('、');
      this.$message.success('应呼 ' + (d.total || 0) + ' 人，成功提交 ' + (d.submitted || 0)
        + ' 路，免打扰跳过 ' + (d.skipped || 0) + ' 人'
        + (skippedNames ? '（' + skippedNames + ' 今日已报平安）' : '')
        + '，失败 ' + ((d.errors || []).length) + ' 路');
      await Promise.all([this.loadCalls(), this.loadSafeAlerts()]);
    },
    async loadSafeAlerts() {
      try {
        const res = await api.get('/guardian/safe-report');
        this.safeAlerts = res.data || [];
      } catch (e) {
        // 提示加载失败不打断主页面
      }
    },
    async confirmCloseEvent(alert, ev) {
      try {
        await this.$confirm(
          alert.elderlyName + ' 今天已报平安，但仍有未处理异常事件 #' + ev.id
          + '（' + ev.triggerCondition + '）。确定由管理员人工确认关闭吗？系统不会自动消警。',
          '确认关闭事件', { type: 'warning' });
      } catch (e) {
        return;
      }
      const res = await api.post('/guardian/safe-report',
        { action: 'closeEvent', eventId: ev.id, confirm: true });
      this.$message.success(res.msg);
      await Promise.all([this.loadEvents(), this.loadSafeAlerts()]);
    },
    async confirmCloseTicket(alert, tk) {
      try {
        await this.$confirm(
          alert.elderlyName + ' 今天已报平安，但仍有未闭环急救工单 #' + tk.id
          + '（' + tk.triggerDesc + '）。确定由管理员人工确认关闭吗？系统不会自动拨打 120 或自动消警。',
          '确认关闭急救工单', { type: 'warning' });
      } catch (e) {
        return;
      }
      const res = await api.post('/guardian/safe-report',
        { action: 'closeTicket', ticketId: tk.id, confirm: true });
      this.$message.success(res.msg);
      await Promise.all([this.loadTickets(), this.loadEvents(), this.loadSafeAlerts()]);
    },
    onCallFilterChange() {
      this.callPage = 1;
      this.loadCalls();
    },
    resetCallFilter() {
      this.callQuery = { days: 0, status: '' };
      this.callPage = 1;
      this.loadCalls();
    },
    onCallPageChange(page) {
      this.callPage = page;
      this.loadCalls();
    },
    onCallSizeChange(size) {
      this.callPageSize = size;
      this.callPage = 1;
      this.loadCalls();
    },
    async loadCalls() {
      const params = { paged: 1, page: this.callPage, pageSize: this.callPageSize };
      if (this.callQuery.days) params.days = this.callQuery.days;
      if (this.callQuery.status) params.judgedStatus = this.callQuery.status;
      const res = await api.get('/guardian/calls', params);
      const d = res.data || {};
      this.calls = d.list || [];
      this.callsTotal = d.total || 0;
      if (!this.calls.length && this.callsTotal > 0 && this.callPage > 1) {
        this.callPage = Math.max(1, Math.ceil(this.callsTotal / this.callPageSize));
        await this.loadCalls();
      }
    },
    onEventFilterChange() {
      this.eventPage = 1;
      this.loadEvents();
    },
    resetEventFilter() {
      this.eventQuery = { days: 0, status: '', path: '' };
      this.eventPage = 1;
      this.loadEvents();
    },
    onEventPageChange(page) {
      this.eventPage = page;
      this.loadEvents();
    },
    onEventSizeChange(size) {
      this.eventPageSize = size;
      this.eventPage = 1;
      this.loadEvents();
    },
    async loadEvents() {
      const params = { paged: 1, page: this.eventPage, pageSize: this.eventPageSize };
      if (this.eventQuery.days) params.days = this.eventQuery.days;
      if (this.eventQuery.status) params.status = this.eventQuery.status;
      if (this.eventQuery.path) params.path = this.eventQuery.path;
      const res = await api.get('/guardian/events', params);
      const d = res.data || {};
      this.events = d.list || [];
      this.eventsTotal = d.total || 0;
      if (!this.events.length && this.eventsTotal > 0 && this.eventPage > 1) {
        this.eventPage = Math.max(1, Math.ceil(this.eventsTotal / this.eventPageSize));
        await this.loadEvents();
      }
    },
    onTicketFilterChange() {
      this.ticketPage = 1;
      this.loadTickets();
    },
    resetTicketFilter() {
      this.ticketQuery = { days: 0, status: '' };
      this.ticketPage = 1;
      this.loadTickets();
    },
    onTicketPageChange(page) {
      this.ticketPage = page;
      this.loadTickets();
    },
    onTicketSizeChange(size) {
      this.ticketPageSize = size;
      this.ticketPage = 1;
      this.loadTickets();
    },
    async loadTickets() {
      const params = { paged: 1, page: this.ticketPage, pageSize: this.ticketPageSize };
      if (this.ticketQuery.days) params.days = this.ticketQuery.days;
      if (this.ticketQuery.status) params.status = this.ticketQuery.status;
      const res = await api.get('/guardian/emergency-tickets', params);
      const d = res.data || {};
      this.tickets = d.list || [];
      this.ticketsTotal = d.total || 0;
      if (!this.tickets.length && this.ticketsTotal > 0 && this.ticketPage > 1) {
        this.ticketPage = Math.max(1, Math.ceil(this.ticketsTotal / this.ticketPageSize));
        await this.loadTickets();
      }
    },
    onFallFilterChange() {
      this.fallPage = 1;
      this.loadFallEvents();
    },
    resetFallFilter() {
      this.fallQuery = { days: 0, status: '' };
      this.fallPage = 1;
      this.loadFallEvents();
    },
    onFallPageChange(page) {
      this.fallPage = page;
      this.loadFallEvents();
    },
    onFallSizeChange(size) {
      this.fallPageSize = size;
      this.fallPage = 1;
      this.loadFallEvents();
    },
    async simulate(callId, answerType, dtmfKey, asrText) {
      const body = { answerType };
      if (dtmfKey !== null && dtmfKey !== undefined) body.dtmfKey = dtmfKey;
      if (asrText) body.asrText = asrText;
      const res = await api.post(`/guardian/calls/${callId}/result`, body);
      this.$message.success(res.msg);
      await Promise.all([this.loadCalls(), this.loadEvents(), this.loadTickets()]);
    },
    async sweep() {
      const res = await api.post('/guardian/events', { action: 'sweep' });
      this.$message.info(res.msg);
      await Promise.all([this.loadEvents(), this.loadCalls()]);
    },
    async confirm(row) {
      try {
        const res = await api.post('/guardian/response/confirm',
          { eventId: row.id, result: '确认安全（管理端演示）' });
        this.$message.success(res.msg);
      } catch (e) {
        this.$message.error(e.message);
      }
      await Promise.all([this.loadEvents(), this.loadSafeAlerts()]);
    },
    async upgrade(row) {
      const res = await api.post('/guardian/events', { eventId: row.id });
      this.$message.info(res.msg);
      await this.loadEvents();
    },
    fmtTime(v) {
      return v ? String(v).replace('T', ' ').slice(0, 16) : '—';
    },
    fmtDateTime(v) {
      return v ? String(v).replace('T', ' ').slice(0, 16) : '—';
    },
    tlEventType(status) {
      if (status === '已关闭') return 'success';
      if (status === '已过期') return 'danger';
      if (status === '待回执') return 'warning';
      if (status === '已升级') return 'info';
      return 'primary';
    },
    /** B 链工单状态时间线：触发 → 转播 → 核实 → 送医决策 → 误报撤销留痕 → 闭环 */
    ticketTimeline(t) {
      const items = [];
      items.push({
        time: this.fmtDateTime(t.createdAt),
        type: 'danger',
        title: '触发求救 · 生成急救工单 #' + t.id,
        lines: ['触发原因：' + (t.triggerDesc || '—'), '当前状态：' + (t.status || '—')]
      });
      items.push({
        time: this.fmtDateTime(t.notifyGridTime),
        type: 'warning',
        title: '转播通知管理员与网格员',
        lines: ['启动 10 分钟核实时限；系统不自动拨打 120，等待管理员核实与决策']
      });
      if (t.escalateLevel > 0) {
        items.push({
          time: this.fmtDateTime(t.deadline),
          type: 'warning',
          title: '超时升级催办（等级 ' + t.escalateLevel + '）',
          lines: [t.escalateNote || '已升级通知社区负责人']
        });
      }
      items.push({
        time: t.gridVerify ? this.fmtDateTime(t.gridVerifyTime) : '待完成',
        type: t.gridVerify ? 'success' : 'info',
        title: '管理员核实' + (t.gridVerify ? '（已回填）' : '（待核实）'),
        lines: ['核实结果：' + (t.gridVerify || '尚未回填核实结果')]
      });
      items.push({
        time: t.decisionTime ? this.fmtDateTime(t.decisionTime) : '待决策',
        type: t.decision === '已送医' ? 'danger' : (t.decision === '无需送医' ? 'success' : 'info'),
        title: '送医决策：' + (t.decision || '未决策'),
        lines: ['决策人：' + (t.decisionBy || '—') + (t.decisionMethod ? ' · ' + t.decisionMethod : '')]
      });
      if (t.revokeRequestBy) {
        items.push({
          time: this.fmtDateTime(t.revokeRequestTime),
          type: 'warning',
          title: '误报撤销申请（家属/网格员现场核实）',
          lines: [
            '申请人：' + t.revokeRequestBy,
            '现场核实及撤销原因：' + (t.revokeRequestReason || '—'),
            t.revoked ? '该申请已通过管理员复核' : '当前状态：待管理员复核，工单仍为未闭环，不直接消警'
          ]
        });
      }
      if (t.revoked) {
        items.push({
          time: this.fmtDateTime(t.revokeTime),
          type: 'info',
          title: '管理员复核撤销',
          lines: [
            '复核意见：' + (t.revokeReason || '—'),
            '复核人：' + (t.revokeBy || '—'),
            '留痕说明：现场申请、复核人、复核时间与工单记录全部保留，不物理删除'
          ]
        });
      }
      if (t.status === '已闭环' && t.closedAt) {
        items.push({
          time: this.fmtDateTime(t.closedAt),
          type: 'success',
          title: '工单闭环',
          lines: ['最终决策：' + (t.decision || '—'), '决策人：' + (t.decisionBy || '—')]
        });
      }
      return items;
    },
    showTicketTimeline(t) {
      this.detail = {
        visible: true,
        title: '急救工单时间线 · ' + (t.elderlyName || '') + ' · 工单 #' + t.id,
        subtitle: 'B 链（紧急）：触发 → 转播 → 管理员核实 → 送医决策 → 误报撤销留痕 → 闭环',
        items: this.ticketTimeline(t)
      };
    },
    /** A 链展示同链路的 L1 → L2 → L3；B 链把工单的核实 → 送医时间线接在后面 */
    async showEventTimeline(row) {
      let list = [];
      try {
        // 分页/筛选后当前列表可能不含同链路全部事件，时间线单独取完整链路
        const res = await api.get('/guardian/events', { chainId: row.chainId });
        if (res.data && Array.isArray(res.data.events)) list = res.data.events;
      } catch (e) {
        // 忽略，退化为当前已加载列表
      }
      if (!list.length) list = this.events.filter(e => e.chainId === row.chainId);
      const chain = list.slice()
        .sort((a, b) => ((a.level || 0) - (b.level || 0)) || ((a.id || 0) - (b.id || 0)));
      if (!chain.some(e => e.id === row.id)) chain.push(row);
      const items = chain.map(e => {
        const lines = [
          '事件 #' + e.id + '：' + (e.triggerCondition || '—'),
          '通知时间：' + this.fmtDateTime(e.notifyTime) + ' · 回执期限：' + this.fmtDateTime(e.deadline)
        ];
        if (e.handleResult) lines.push('处理结果：' + e.handleResult);
        if (e.closedAt) lines.push('关闭时间：' + this.fmtDateTime(e.closedAt));
        return {
          time: this.fmtDateTime(e.notifyTime || e.createdAt),
          type: this.tlEventType(e.status),
          title: 'L' + e.level + ' ' + e.path + '链 · ' + e.targetType + ' · ' + e.status,
          lines
        };
      });
      const ticketId = chain.map(e => (e.targetType === '急救工单' ? e.targetId : null)).find(id => id);
      if (ticketId) {
        let t = this.tickets.find(x => x.id === ticketId);
        if (!t) {
          try {
            const tRes = await api.get('/guardian/emergency-tickets', { paged: 1, page: 1, pageSize: 200 });
            const tList = (tRes.data && tRes.data.list) || [];
            t = tList.find(x => x.id === ticketId);
          } catch (e) {
            // 忽略，按无工单详情展示事件时间线
          }
        }
        if (t) items.push(...this.ticketTimeline(t));
      }
      this.detail = {
        visible: true,
        title: '事件时间线 · ' + (row.elderlyName || '') + ' · ' + row.chainId,
        subtitle: row.path === 'B'
          ? 'B 链（紧急）：事件 → 工单转播 → 管理员核实 → 送医决策 → 误报撤销留痕'
          : 'A 链（异常核实）：L1 管理员 30 分钟 → L2 管理员 30 分钟 → L3 网格员上门 60 分钟（最终兜底终止）',
        items
      };
    },
    /** ③ 管理员核实回填：只写核实结果，不闭环、不依赖家属 */
    async verifyTicket(row) {
      const result = (row._verify || '').trim();
      if (!result) {
        this.$message.warning('请先填写管理员核实结果');
        return;
      }
      const res = await api.post('/guardian/emergency-tickets',
        { action: 'verify', id: row.id, result });
      this.$message.success(res.msg);
      await Promise.all([this.loadTickets(), this.loadSafeAlerts()]);
    },
    adminVerified(row) {
      return !!(row.gridVerify || '').trim();
    },
    /** 平安守护的送医决策统一由管理员在核实后完成。 */
    canDecide(row) {
      return row.status === '未闭环';
    },
    async decide(row, decision) {
      if (!this.adminVerified(row)) {
        this.$message.warning('请先回填管理员核实结果，再做出送医决策');
        return;
      }
      const res = await api.post('/guardian/emergency-tickets',
        { action: 'decision', id: row.id, decision, method: '管理端决策' });
      this.$message.success(res.msg);
      await Promise.all([this.loadTickets(), this.loadEvents(), this.loadSafeAlerts()]);
    },
    /** ⑤-A 撤销第一层：网格员现场核实为误报后提交撤销申请，等待管理员复核 */
    async requestRevoke(row) {
      const reason = (row._reason || '').trim();
      if (!reason) {
        this.$message.warning('请填写现场核实情况和撤销原因');
        return;
      }
      const res = await api.post('/guardian/emergency-tickets', { action: 'requestRevoke', id: row.id, reason });
      this.$message.success(res.msg);
      await this.loadTickets();
    },
    /** ⑤-B 撤销第二/三层：管理员复核后执行撤销，必须填写复核意见并留痕 */
    async revoke(row) {
      const reason = (row._reason || '').trim();
      if (!reason) {
        this.$message.warning('管理员复核撤销必须填写复核意见');
        return;
      }
      const res = await api.post('/guardian/emergency-tickets', { action: 'revoke', id: row.id, reason });
      this.$message.success(res.msg);
      await Promise.all([this.loadTickets(), this.loadEvents(), this.loadSafeAlerts()]);
    }
  }
};
</script>

<style scoped>
.fall-alert-head { display: flex; align-items: center; justify-content: space-between; margin-bottom: 12px; }
.fall-alert-name { font-size: 20px; font-weight: 700; color: #c22a22; }
.fall-alert p { margin: 8px 0; font-size: 14px; color: #3d342c; }
.fall-alert-photo { width: 100%; max-height: 300px; object-fit: cover; border-radius: 8px; margin: 10px 0; display: block; border: 1px solid #f0d6d3; }
.verify-cell { display: flex; flex-direction: column; gap: 2px; font-size: 13px; line-height: 1.5; }
.op-row { display: flex; gap: 6px; flex-wrap: wrap; }
.safe-alert-card { border: 1px solid #f0d39e; background: #fffaf0; margin-bottom: 16px; }
.safe-alert-head { display: flex; flex-wrap: wrap; align-items: baseline; gap: 10px; margin-bottom: 10px; color: #8a5a16; }
.safe-alert-head strong { font-size: 15px; }
.safe-alert-elder { padding: 10px 0; border-top: 1px dashed #ecd9b6; }
.safe-alert-info { display: flex; flex-wrap: wrap; align-items: baseline; gap: 8px; margin-bottom: 6px; }
.safe-alert-report { color: #8a4b0f; font-size: 13px; }
.safe-alert-items { display: flex; flex-direction: column; gap: 6px; }
.safe-alert-item { display: flex; align-items: center; justify-content: space-between; gap: 12px; padding: 6px 10px; border-radius: 6px; background: #fff; border: 1px solid #f3e4c8; font-size: 13px; color: #5b4a33; }
.guardian-tabs-card { padding-top: 6px; }
.guardian-filter { display: flex; flex-wrap: wrap; align-items: center; gap: 10px; margin-bottom: 12px; }
.guardian-pager { display: flex; justify-content: flex-end; margin-top: 12px; }
.chain-card { padding: 0; margin-bottom: 16px; overflow: hidden; border: 1px solid #e7efe9; border-radius: 12px; }
.chain-summary { display: flex; flex-wrap: wrap; align-items: baseline; gap: 12px; padding: 13px 16px; cursor: pointer; background: linear-gradient(90deg, #f1f8f4 0%, #f8fbf9 60%, #fffaf0 100%); list-style: none; }
.chain-summary::-webkit-details-marker { display: none; }
.chain-summary-title { font-size: 15px; font-weight: 700; color: #245b45; }
.chain-summary-steps { font-size: 13px; color: #4f6b5f; }
.chain-summary-tip { margin-left: auto; font-size: 12px; color: #8a9a91; }
.chain-body { padding: 14px 16px 16px; border-top: 1px solid #e7efe9; }
.chain-row { display: grid; grid-template-columns: minmax(0, 1.05fr) 24px minmax(0, 1.1fr) 24px minmax(0, 1.5fr) 24px minmax(0, 0.95fr); align-items: stretch; }
.chain-arrow { display: flex; align-items: center; justify-content: center; font-size: 20px; font-weight: 700; color: #a9bdb2; }
.chain-col { display: flex; flex-direction: column; gap: 8px; }
.chain-col-title { font-size: 13px; font-weight: 700; color: #2f5d4a; padding-bottom: 2px; border-bottom: 2px solid #dfeee5; }
.chain-node { padding: 8px 10px; border-radius: 8px; border: 1px solid #e4ece6; background: #fbfdfb; font-size: 12.5px; line-height: 1.55; color: #57685f; }
.chain-node strong { display: block; font-size: 13px; color: #2f4f40; }
.chain-node small { display: block; font-size: 11.5px; line-height: 1.55; color: #7f8f86; }
.chain-node.entry { border-left: 3px solid #4f8f70; }
.chain-node.judge { border-left: 3px solid #c08a2f; background: #fffdf7; }
.chain-node.note { border: 1px dashed #d8c9a8; background: #fffbf2; font-size: 11.5px; color: #8a6a33; }
.chain-node.note.red { border-color: #efc4c0; background: #fff8f7; color: #b0483f; }
.chain-node.ledger { border-left: 3px solid #4d7ea8; background: #f8fbff; }
.chain-branch { padding: 9px 10px; border-radius: 8px; font-size: 12px; line-height: 1.65; }
.chain-branch strong { display: block; margin-bottom: 2px; font-size: 13px; }
.chain-branch.a { border: 1px solid #f0dfb8; background: #fffcf3; color: #7a6335; }
.chain-branch.b { border: 1px solid #f0c7c2; background: #fff8f7; color: #8c4a42; }
.chain-foot { margin-top: 10px; padding: 7px 10px; border-radius: 6px; background: #f6faf7; font-size: 12px; color: #57705f; }
@media (max-width: 1100px) {
  .chain-row { grid-template-columns: minmax(0, 1fr); gap: 8px; }
  .chain-arrow { transform: rotate(90deg); height: 16px; }
}
.tl-sub { margin-bottom: 14px; padding: 8px 10px; border-radius: 6px; background: #f5faf7; font-size: 12.5px; color: #4f6b5f; }
.tl-title { margin-bottom: 3px; font-size: 13.5px; font-weight: 700; color: #31493d; }
.tl-line { font-size: 12.5px; line-height: 1.7; color: #64756b; }
.rules-card { padding: 14px 16px 16px; border: 1px solid #e7efe9; border-radius: 12px; background: #fbfcfa; }
.rules-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px 20px; }
.rule-item { padding: 10px 12px; border: 1px solid #e7efe9; border-radius: 8px; background: #fff; }
.rule-item strong { display: block; margin-bottom: 4px; font-size: 13.5px; color: #2f5d4a; }
.rule-item p { margin: 0; font-size: 12.5px; line-height: 1.75; color: #5f6f66; }
@media (max-width: 900px) { .rules-grid { grid-template-columns: minmax(0, 1fr); } }
</style>
