<template>
  <div class="page hm-page">
    <div class="hm-head">
      <h2 class="page-title">健康档案</h2>
      <p class="muted">健康指标与吃药提醒分开查看：记录血压血糖变化，也可以设置定点吃药闹钟，家属同步关注。</p>
    </div>

    <div v-if="loadError" class="card hm-error">
      <p class="muted hm-error-text">{{ loadError }}</p>
      <button class="btn" type="button" @click="load">重新加载</button>
    </div>

    <template v-else>
      <section v-if="elders.length > 1" class="card hm-elders">
        <span class="muted">选择老人档案：</span>
        <button
          v-for="e in elders"
          :key="e.id"
          type="button"
          class="elder-chip"
          :class="{ active: e.id === currentElderlyId }"
          @click="switchElder(e.id)"
        >{{ e.name }}</button>
      </section>

      <div class="hm-switch" :class="'switch-' + activeTab">
        <span class="hm-switch-label">请选择要查看的功能</span>
        <div class="hm-main-tabs" role="tablist" aria-label="健康服务切换">
          <button
            type="button" role="tab" class="medicine-tab" :class="{ on: activeTab === 'medicine' }"
            :aria-selected="activeTab === 'medicine'" @click="switchTab('medicine')"
          >
            <span class="hm-tab-icon">药</span>
            <span class="hm-tab-copy">
              <strong>吃药提醒</strong>
              <small>今日任务 · 定点闹钟</small>
            </span>
            <span class="hm-tab-state">{{ activeTab === 'medicine' ? '当前' : '切换' }}</span>
          </button>
          <button
            type="button" role="tab" class="health-tab" :class="{ on: activeTab === 'metrics' }"
            :aria-selected="activeTab === 'metrics'" @click="switchTab('metrics')"
          >
            <span class="hm-tab-icon">康</span>
            <span class="hm-tab-copy">
              <strong>健康档案</strong>
              <small>血压血糖 · 趋势与异常</small>
            </span>
            <span class="hm-tab-state">{{ activeTab === 'metrics' ? '当前' : '切换' }}</span>
          </button>
        </div>
      </div>

      <div v-show="activeTab === 'medicine'" class="hm-tab-panel" role="tabpanel">
      <div class="rx-grid">
        <section class="card rx-card rx-today">
          <header class="sec-head">
            <span class="sec-dot orange"></span>
            <h3>今日吃药提醒</h3>
            <div class="rule-head-actions">
              <span class="sec-count">{{ tasks.length }} 条</span>
              <button v-if="tasks.length" type="button" class="rule-edit-btn rule-head-edit" @click="toggleTaskEditMode">{{ taskEditMode ? '完成' : '编辑' }}</button>
            </div>
          </header>
          <p v-if="taskEditMode && !editingTaskId" class="rule-edit-tip">请点击下面一条提醒，修改今天的时间和状态</p>
          <p v-if="taskMessage" class="rule-message">{{ taskMessage }}</p>
          <div v-if="data.unconfirmedMedicineToday" class="rx-notice">
            今天还有吃药提醒未确认：若同时出现外呼异常（无人接听等），系统会生成异常事件通知管理员核实；仅未确认不会单独告警。
          </div>
          <p v-if="tasks.length === 0" class="muted rx-empty">今日暂无吃药提醒任务。</p>
          <ul v-else class="rx-list">
            <li
              v-for="t in tasks"
              :key="t.id"
              class="rx-item"
              :class="{ done: t.confirmStatus === '已确认', editing: editingTaskId === t.id, selectable: taskEditMode && editingTaskId !== t.id }"
              :tabindex="taskEditMode && editingTaskId !== t.id ? 0 : -1"
              @click="selectTaskForEdit(t)" @keyup.enter="selectTaskForEdit(t)"
            >
              <template v-if="editingTaskId !== t.id">
                <div class="rx-main">
                  <strong class="rx-title">{{ textOf(t) }}</strong>
                  <span class="rx-meta">计划时间 {{ t.planTime }}</span>
                </div>
                <span class="tag" :class="t.confirmStatus === '已确认' ? 'ok' : 'warn'">{{ t.confirmStatus }}</span>
                <div class="rx-actions">
                  <span @click.stop><TtsButton :text="textOf(t)" :elderly-id="t.elderlyId" /></span>
                  <button class="btn green" type="button" :disabled="t.confirmStatus === '已确认'" @click.stop="confirmTask(t)">我已确认</button>
                </div>
              </template>
              <div v-else class="rule-edit-form task-edit-form">
                <p class="task-edit-title">{{ textOf(t) }}</p>
                <div class="rule-edit-grid">
                  <label class="field rule-edit-wide">
                    <span>药品名称</span>
                    <input v-model="taskForm.medicineName" class="input" maxlength="60" placeholder="例如：降压药，每日一次，饭后服用" />
                  </label>
                  <label class="field">
                    <span>今天的计划时间</span>
                    <input v-model="taskForm.time" class="input" type="time" step="60" />
                  </label>
                  <label class="field">
                    <span>确认状态</span>
                    <select v-model="taskForm.confirmStatus" class="input">
                      <option value="未确认">未确认</option><option value="已确认">已确认</option>
                    </select>
                  </label>
                </div>
                <p v-if="taskError" class="rule-edit-error">{{ taskError }}</p>
                <div class="rule-edit-actions">
                  <button type="button" class="btn rule-delete-btn" :disabled="taskSaving" @click="deleteTask">删除这条</button>
                  <button type="button" class="btn green" :disabled="taskSaving" @click="saveTask">{{ taskSaving ? '正在保存…' : '保存修改' }}</button>
                  <button type="button" class="btn plain" :disabled="taskSaving" @click="cancelEditTask">取消</button>
                </div>
              </div>
            </li>
          </ul>
        </section>

        <section class="card rx-card">
          <header class="sec-head">
            <span class="sec-dot clock"></span>
            <h3>吃药定点闹钟</h3>
            <span class="sec-count">{{ alarms.length }} 个时间点</span>
          </header>
          <p class="muted rx-desc">
            把吃药时间设成具体钟点（如 08:00、12:30、20:00），到点自动弹窗并语音播报，像闹钟一样定点提醒。
          </p>

          <div class="alarm-list">
            <div
              v-for="a in alarms"
              :key="a.id"
              class="alarm-chip"
              :class="{ off: a.enabled !== 1, fired: a.firedToday }"
            >
              <span class="alarm-clock">{{ a.alarmTime }}</span>
              <span class="alarm-name">{{ a.medicineName || '吃药' }}</span>
              <span class="tag" :class="a.firedToday ? 'ok' : (a.enabled === 1 ? 'info' : '')">
                {{ a.firedToday ? '今日已吃' : (a.enabled === 1 ? '已开启' : '已关闭') }}
              </span>
              <button type="button" class="mini-btn" @click="toggleAlarm(a)">{{ a.enabled === 1 ? '关闭' : '开启' }}</button>
              <button type="button" class="mini-btn danger" @click="removeAlarm(a)">删除</button>
            </div>
            <p v-if="alarms.length === 0" class="muted rx-empty">还没有吃药闹钟，在下面添加一个时间点吧。</p>
          </div>

          <div class="alarm-add">
            <input v-model="newTime" class="input alarm-time-input" type="time" step="60" />
            <input v-model="newName" class="input" maxlength="20" placeholder="药品名称，例如 降压药" />
            <button type="button" class="btn alarm-save-btn" @click="addAlarm">添加闹钟</button>
          </div>

          <div class="row alarm-foot">
            <span class="muted">下次响铃：{{ nextAlarmText }}</span>
            <span class="muted">今日已确认 {{ alarmStore.confirmedToday || 0 }} 次</span>
            <button
              v-if="notifySupported && notifyPerm !== 'granted'"
              type="button" class="btn plain" @click="askNotify">开启浏览器通知</button>
          </div>
          <p v-if="alarmMsg" class="alarm-msg">{{ alarmMsg }}</p>
        </section>

        <section class="card rx-rules">
          <header class="sec-head">
            <span class="sec-dot"></span>
            <h3>长期提醒规则</h3>
            <div class="rule-head-actions">
              <span class="sec-count">{{ reminders.length }} 条</span>
              <button v-if="reminders.length" type="button" class="rule-edit-btn rule-head-edit" @click="toggleRuleEditMode">{{ ruleEditMode ? '完成' : '编辑' }}</button>
            </div>
          </header>
          <p v-if="ruleEditMode && !editingReminderId" class="rule-edit-tip">请点击下面一条提醒进行修改</p>
          <p v-if="reminderMessage" class="rule-message">{{ reminderMessage }}</p>
          <p v-if="!reminders.length" class="muted rx-empty">暂无长期提醒规则。</p>
          <ul v-else class="rule-list">
            <li
              v-for="r in reminders" :key="r.id" class="rule-item"
              :class="{ editing: editingReminderId === r.id, selectable: ruleEditMode && editingReminderId !== r.id }"
              :tabindex="ruleEditMode && editingReminderId !== r.id ? 0 : -1"
              @click="selectReminderForEdit(r)" @keyup.enter="selectReminderForEdit(r)"
            >
              <template v-if="editingReminderId !== r.id">
                <div class="rule-main">
                  <span class="rule-type">{{ r.type }}</span>
                  <span class="rule-content">{{ r.content }}</span>
                </div>
                <div class="rule-meta">
                  <span class="rule-cycle">周期：{{ cronToText(r.repeatRule) }}</span>
                  <div class="rule-actions">
                    <span class="tag" :class="r.enabled === 1 ? 'ok' : 'info'">{{ r.enabled === 1 ? '已启用' : '已停用' }}</span>
                    <span class="rule-tts" @click.stop><TtsButton :text="r.type + '提醒：' + r.content" :elderly-id="r.elderlyId" /></span>
                  </div>
                </div>
              </template>
              <div v-else class="rule-edit-form">
                <div class="rule-edit-grid">
                  <label class="field">
                    <span>提醒类型</span>
                    <input v-model="reminderForm.type" class="input" maxlength="20" />
                  </label>
                  <label class="field">
                    <span>重复周期</span>
                    <select v-model="reminderForm.frequency" class="input">
                      <option value="DAILY">每天</option>
                      <option value="WEEKLY">每周</option>
                      <option value="MONTHLY">每月</option>
                    </select>
                  </label>
                  <label class="field rule-edit-wide">
                    <span>提醒内容</span>
                    <textarea v-model="reminderForm.content" class="input" rows="2" maxlength="200"></textarea>
                  </label>
                  <label v-if="reminderForm.frequency === 'WEEKLY'" class="field">
                    <span>星期</span>
                    <select v-model="reminderForm.weekday" class="input">
                      <option value="MON">周一</option><option value="TUE">周二</option>
                      <option value="WED">周三</option><option value="THU">周四</option>
                      <option value="FRI">周五</option><option value="SAT">周六</option>
                      <option value="SUN">周日</option>
                    </select>
                  </label>
                  <label v-if="reminderForm.frequency === 'MONTHLY'" class="field">
                    <span>每月几号</span>
                    <input v-model.number="reminderForm.monthDay" class="input" type="number" min="1" max="31" />
                  </label>
                  <label class="field">
                    <span>提醒时间</span>
                    <input v-model="reminderForm.time" class="input" type="time" step="60" />
                  </label>
                  <label class="field">
                    <span>启用状态</span>
                    <select v-model.number="reminderForm.enabled" class="input">
                      <option :value="1">启用</option><option :value="0">停用</option>
                    </select>
                  </label>
                </div>
                <p v-if="reminderError" class="rule-edit-error">{{ reminderError }}</p>
                <div class="rule-edit-actions">
                  <button type="button" class="btn rule-delete-btn" :disabled="reminderSaving" @click="deleteReminder">删除这条</button>
                  <button type="button" class="btn green" :disabled="reminderSaving" @click="saveReminder">{{ reminderSaving ? '正在保存…' : '保存修改' }}</button>
                  <button type="button" class="btn plain" :disabled="reminderSaving" @click="cancelEditReminder">取消</button>
                </div>
              </div>
            </li>
          </ul>
        </section>
      </div>
      </div>

      <div v-show="activeTab === 'metrics'" class="hm-tab-panel" role="tabpanel">
      <div class="hm-grid">
        <section class="card hm-form">
          <header class="sec-head">
            <span class="sec-dot"></span>
            <h3>{{ compactForm ? '记录健康数据' : '录入一条测量' }}</h3>
          </header>

          <div class="report-ai" :class="{ 'elder-report-simple': compactForm }">
            <div class="report-ai-head">
              <span v-if="!compactForm" class="report-ai-badge">AI</span>
              <div>
                <strong>{{ compactForm ? '拍张照片，AI 自动读出数值（可选）' : '检查结果拍照识别' }}</strong>
                <small v-if="!compactForm">血压、血糖检查单或测量仪照片 · JPG/PNG · 识别后请核对</small>
              </div>
            </div>
            <div class="report-pick-actions">
              <button v-if="!compactForm" type="button" class="report-pick primary" :disabled="reportBusy" @click="pickReport('camera')">拍照识别</button>
              <button type="button" class="report-pick" :disabled="reportBusy" @click="pickReport('file')">{{ compactForm ? '上传照片' : '上传检查单' }}</button>
              <span>JPG / PNG · 识别后请核对</span>
            </div>
            <input ref="reportCamera" type="file" accept="image/*" capture="environment" hidden @change="onReportFile" />
            <input ref="reportFile" type="file" accept="image/*" hidden @change="onReportFile" />

            <div v-if="reportPreview" class="report-preview">
              <img :src="reportPreview" alt="待识别检查单" />
              <div class="report-preview-copy">
                <strong>{{ reportBusy ? (compactForm ? '正在看照片，请稍候…' : 'AI 正在识别检查单…') : '检查单照片已就绪' }}</strong>
                <span>照片仅用于本次识别，不会保存到健康档案</span>
                <div class="report-preview-actions">
                  <button v-if="!reportBusy" type="button" @click="recognizeReport">重新识别</button>
                  <button type="button" :disabled="reportBusy" @click="clearReport">移除照片</button>
                </div>
              </div>
            </div>
            <p v-if="reportBusy && !reportPreview" class="report-message">正在处理照片…</p>
            <p v-if="reportError" class="report-error">{{ reportError }}</p>
            <p v-else-if="reportMessage && !reportItems.length" class="report-message">{{ reportMessage }}</p>

            <div v-if="reportItems.length" class="report-results">
              <span class="report-result-title">{{ compactForm ? '照片里有这些数值，请选择一项：' : '识别到以下指标，请核对后填入：' }}</span>
              <div v-for="(item, index) in reportItems" :key="item.metricType + index" class="report-result-item">
                <span class="report-result-type">{{ item.metricType }}</span>
                <strong>{{ item.valueText }}</strong>
                <button type="button" @click="fillReport(item)">{{ compactForm ? '用这个数值' : '填入表单' }}</button>
              </div>
            </div>
            <details v-if="reportText" class="report-text">
              <summary>{{ compactForm ? '查看照片里的文字' : '查看检查单识别文字' }}</summary>
              <pre>{{ reportText }}</pre>
            </details>
          </div>

          <div :class="{ 'elder-entry-panel': compactForm }">
            <div :class="{ 'elder-entry-head': compactForm }">
              <p v-if="compactForm" class="elder-step">1. 填写测量数据</p>
              <div class="type-switch">
                <button type="button" class="bp-btn" :class="{ active: form.metricType === '血压' }" @click="switchType('血压')">血压</button>
                <button type="button" class="glucose-btn" :class="{ active: form.metricType === '血糖' }" @click="switchType('血糖')">血糖</button>
              </div>
            </div>

          <template v-if="form.metricType === '血压'">
            <div class="field-pair">
              <label class="field">
                <span>收缩压（高压）</span>
                <input v-model="form.systolic" class="input" type="number" inputmode="numeric" placeholder="例如 135" />
              </label>
              <label class="field">
                <span>舒张压（低压）</span>
                <input v-model="form.diastolic" class="input" type="number" inputmode="numeric" placeholder="例如 85" />
              </label>
              <label class="field">
                <span>脉搏（可选）</span>
                <input v-model="form.pulse" class="input" type="number" inputmode="numeric" placeholder="例如 76" />
              </label>
            </div>
          </template>

          <template v-else>
            <label class="field">
              <span>血糖（mmol/L）</span>
              <input v-model="form.glucose" class="input" type="number" step="0.1" inputmode="decimal" placeholder="例如 6.4" />
            </label>
          </template>
          </div>

          <button v-if="compactForm" type="button" class="elder-more-toggle" @click="showMoreFields = !showMoreFields">
            {{ showMoreFields ? '收起日期或备注' : '修改日期或备注（可不填）' }}
          </button>
          <div v-if="!compactForm || showMoreFields" class="measure-meta">
            <div class="field">
              <span class="field-label">测量时间</span>
              <div class="row">
                <input v-model="form.measureTime" class="input time-input" type="datetime-local" />
                <button type="button" class="btn plain" @click="resetTime">现在</button>
              </div>
            </div>

            <label class="field">
              <span>备注（可选）</span>
              <input v-model="form.remark" class="input" maxlength="40" placeholder="例如 早饭后、服药后" />
            </label>
          </div>

          <button type="button" class="btn wide save-metric-btn" :disabled="saving" @click="save">
            {{ saving ? '正在保存…' : (compactForm ? '2. 确认保存' : '保存这条记录') }}
          </button>
          <p v-if="formMsg" class="form-msg" :class="{ danger: formDanger }">{{ formMsg }}</p>
          <p v-if="summary.lastRecordTime" class="muted last-time">最近一次录入：{{ summary.lastRecordTime }}</p>
        </section>

        <section class="card hm-overview">
          <header class="sec-head">
            <span class="sec-dot orange"></span>
            <h3>近 {{ days }} 天概览</h3>
          </header>

          <div class="metric-grid">
            <div class="metric-box">
              <span class="metric-label">最新血压</span>
              <strong class="metric-value">{{ latestBpText }}</strong>
              <small class="muted">{{ latestBpTime }}</small>
            </div>
            <div class="metric-box">
              <span class="metric-label">最新血糖</span>
              <strong class="metric-value">{{ latestGlucoseText }}</strong>
              <small class="muted">{{ latestGlucoseTime }}</small>
            </div>
            <div class="metric-box">
              <span class="metric-label">平均血压</span>
              <strong class="metric-value">{{ avgBpText }}</strong>
              <small class="muted">共 {{ summary.bpCount || 0 }} 次</small>
            </div>
            <div class="metric-box" :class="{ alert: (summary.abnormalCount || 0) > 0 }">
              <span class="metric-label">异常次数</span>
              <strong class="metric-value">{{ summary.abnormalCount || 0 }} 次</strong>
              <small class="muted">{{ (summary.abnormalCount || 0) > 0 ? '需要重点关注' : '指标平稳' }}</small>
            </div>
          </div>

          <div class="abnormal-panel">
            <h4>异常提醒</h4>
            <p v-if="!abnormalRecords.length" class="abnormal-none">
              近 {{ days }} 天没有异常记录，继续保持。
            </p>
            <ul v-else class="abnormal-list">
              <li v-for="r in abnormalRecords.slice(0, 4)" :key="r.id">
                <span class="alert-dot" aria-hidden="true"></span>
                <span class="alert-main">
                  <strong>{{ r.metricType }} {{ valueText(r) }}</strong>
                  <span class="alert-when">{{ shortTime(r.measureTime) }} · 录入人 {{ r.recorderName || '—' }}</span>
                  <em>{{ r.abnormalDesc || '数值异常，请关注' }}</em>
                </span>
              </li>
            </ul>
          </div>
        </section>
      </div>

      <section class="card hm-chart-card">
        <header class="between chart-head">
          <div class="sec-head">
            <span class="sec-dot"></span>
            <h3>趋势曲线</h3>
          </div>
          <div class="row chart-switch">
            <div class="seg">
              <button type="button" :class="{ active: chartType === '血压' }" @click="chartType = '血压'">血压</button>
              <button type="button" :class="{ active: chartType === '血糖' }" @click="chartType = '血糖'">血糖</button>
            </div>
            <div class="seg">
              <button v-for="d in [7, 30, 90]" :key="d" type="button" :class="{ active: days === d }" @click="changeDays(d)">{{ d }} 天</button>
            </div>
          </div>
        </header>

        <div v-if="!chart" class="empty-state">还没有{{ chartType }}记录，先在上方录入一条吧</div>
        <div v-else class="chart-wrap">
          <svg class="chart-svg" :viewBox="'0 0 ' + chart.W + ' ' + chart.H" role="img" :aria-label="chartType + '趋势曲线'">
            <line
              v-for="t in chart.yTicks" :key="'gy' + t.v"
              class="grid-line"
              :x1="chart.padL" :x2="chart.W - chart.padR" :y1="t.y" :y2="t.y" />
            <text
              v-for="t in chart.yTicks" :key="'ty' + t.v"
              class="axis-text" :x="chart.padL - 8" :y="t.y + 4" text-anchor="end">{{ t.label }}</text>
            <text
              v-for="t in chart.xTicks" :key="'tx' + t.x"
              class="axis-text" :x="t.x" :y="chart.H - 12" text-anchor="middle">{{ t.label }}</text>

            <line
              v-if="chart.threshold"
              class="threshold-line"
              :x1="chart.padL" :x2="chart.W - chart.padR" :y1="chart.threshold.y" :y2="chart.threshold.y" />
            <text
              v-if="chart.threshold"
              class="threshold-text" :x="chart.W - chart.padR" :y="chart.threshold.y - 7" text-anchor="end">
              {{ chart.threshold.label }}
            </text>

            <polygon v-if="chart.area" class="series-area" :points="chart.area" />
            <polyline
              v-for="s in chart.series" :key="'l' + s.key"
              class="series-line" :points="s.pts" :stroke="s.color" />

            <g v-for="s in chart.series" :key="'p' + s.key">
              <template v-for="p in s.points" :key="s.key + '-' + p.id">
                <circle v-if="p.level >= 2" class="dot-halo" :cx="p.x" :cy="p.y" r="9" />
                <circle
                  class="dot" :cx="p.x" :cy="p.y"
                  :r="p.level >= 2 ? 5.6 : (p.level === 1 ? 4.6 : 3.6)"
                  :fill="dotColor(p.level)" @click="select(p)">
                  <title>{{ p.time }} · {{ p.label }}</title>
                </circle>
                <text
                  v-if="p.level >= 1" class="dot-label" :class="'lv' + p.level"
                  :x="p.x" :y="p.y - 10" text-anchor="middle">{{ p.v }}</text>
              </template>
            </g>
          </svg>

          <div class="chart-legend">
            <span v-for="s in chart.series" :key="'lg' + s.key" class="legend-item">
              <i :style="{ background: s.color }"></i>{{ s.name }}
            </span>
            <span v-if="chart.threshold" class="legend-item">
              <i class="legend-dash"></i>{{ chart.threshold.label }}
            </span>
            <span class="legend-item"><i style="background:#c84e4b"></i>异常（标红）</span>
            <span class="legend-item"><i style="background:#d98f34"></i>偏高</span>
          </div>

          <div v-if="selected" class="point-detail">
            <strong>{{ selected.time }}</strong>
            <span>{{ selected.label }}</span>
            <span v-if="selected.remark" class="muted">备注：{{ selected.remark }}</span>
            <span v-if="selected.desc" class="detail-alert">{{ selected.desc }}</span>
          </div>
        </div>
      </section>

      <section class="card hm-records">
        <header class="between">
          <div class="sec-head">
            <span class="sec-dot orange"></span>
            <h3>最近记录</h3>
          </div>
          <span class="muted">共 {{ records.length }} 条 · 显示近 {{ days }} 天</span>
        </header>
        <p v-if="!records.length" class="empty-state">暂无记录</p>
        <ul v-else class="record-list">
          <li v-for="r in records.slice(0, 12)" :key="r.id" class="record-item" :class="{ danger: r.abnormal >= 2 }">
            <span class="record-time">{{ shortTime(r.measureTime) }}</span>
            <span class="record-type">{{ r.metricType }}</span>
            <strong class="record-value">{{ valueText(r) }}</strong>
            <span class="tag" :class="levelTag(r)">{{ levelText(r) }}</span>
            <span v-if="r.abnormalDesc" class="record-desc">{{ r.abnormalDesc }}</span>
            <span class="record-by">{{ r.recorderRole === 'FAMILY' ? '家属录入' : (r.recorderRole === 'ELDER' ? '本人录入' : '网格员录入') }}</span>
            <button type="button" class="del-btn" @click="remove(r)">删除</button>
          </li>
        </ul>
      </section>
      </div>
    </template>
  </div>
</template>

<script>
import api from '../api';
import TtsButton from '../components/TtsButton.vue';
import { store } from '../store';
import { cronToText } from '../cron';
import { alarmStore, notifyAlarmsChanged } from '../alarms';

function pad(n) { return n < 10 ? '0' + n : '' + n; }

function nowLocalStr() {
  const d = new Date();
  return d.getFullYear() + '-' + pad(d.getMonth() + 1) + '-' + pad(d.getDate())
    + 'T' + pad(d.getHours()) + ':' + pad(d.getMinutes());
}

export default {
  components: { TtsButton },
  data() {
    return {
      days: 30,
      chartType: '血压',
      elders: [],
      currentElderlyId: 0,
      records: [],
      summary: {},
      reminders: [],
      editingReminderId: 0,
      ruleEditMode: false,
      reminderSaving: false,
      reminderError: '',
      reminderMessage: '',
      reminderForm: { id: 0, type: '', content: '', frequency: 'DAILY', weekday: 'MON', monthDay: 1, time: '08:00', enabled: 1 },
      tasks: [],
      editingTaskId: 0,
      taskEditMode: false,
      taskSaving: false,
      taskError: '',
      taskMessage: '',
      taskForm: { id: 0, date: '', time: '08:00', confirmStatus: '未确认', medicineName: '' },
      data: {},
      alarmStore,
      newTime: '08:00',
      newName: '',
      alarmMsg: '',
      notifySupported: typeof window !== 'undefined' && !!window.Notification,
      notifyPerm: typeof window !== 'undefined' && window.Notification ? window.Notification.permission : 'denied',
      form: {
        metricType: '血压',
        systolic: '',
        diastolic: '',
        pulse: '',
        glucose: '',
        measureTime: nowLocalStr(),
        remark: ''
      },
      saving: false,
      formMsg: '',
      formDanger: false,
      reportPreview: '',
      reportImageBase64: '',
      reportBusy: false,
      reportError: '',
      reportText: '',
      reportItems: [],
      reportMessage: '',
      showMoreFields: false,
      loadError: '',
      selected: null
    };
  },
  computed: {
    compactForm() {
      const role = store.user ? store.user.role : '';
      return role === 'ELDER' || role === 'FAMILY';
    },
    activeTab() {
      return this.$route.query.tab === 'metrics' ? 'metrics' : 'medicine';
    },
    chartRecords() {
      return this.records
        .filter(r => r.metricType === this.chartType)
        .slice()
        .sort((a, b) => this.ts(a.measureTime) - this.ts(b.measureTime));
    },
    abnormalRecords() {
      return this.records.filter(r => (r.abnormal || 0) >= 2);
    },
    latestBp() { return this.summary.latestBp || null; },
    latestGlucose() { return this.summary.latestGlucose || null; },
    latestBpText() {
      const b = this.latestBp;
      return b ? b.systolic + '/' + b.diastolic : '—';
    },
    latestBpTime() { return this.latestBp ? this.shortTime(this.latestBp.measureTime) : '暂无记录'; },
    latestGlucoseText() { return this.latestGlucose ? this.latestGlucose.glucose + '' : '—'; },
    latestGlucoseTime() { return this.latestGlucose ? this.shortTime(this.latestGlucose.measureTime) : '暂无记录'; },
    avgBpText() {
      if (this.summary.avgSystolic == null || this.summary.avgSystolic === undefined) { return '—'; }
      return Math.round(this.summary.avgSystolic) + '/' + Math.round(this.summary.avgDiastolic);
    },
    chart() { return this.buildChart(); },
    alarms() { return alarmStore.alarms || []; },
    nextAlarmText() {
      const list = this.alarms.filter(a => a.enabled === 1);
      if (!list.length) { return '未设置'; }
      const now = new Date();
      const nowMinutes = now.getHours() * 60 + now.getMinutes();
      let best = null;
      for (const a of list) {
        const parts = String(a.alarmTime || '').split(':');
        const m = Number(parts[0]) * 60 + Number(parts[1]);
        if (m > nowMinutes + 1 && (best === null || m < best.minutes)) {
          best = { minutes: m, text: a.alarmTime };
        }
      }
      if (best) {
        const diff = best.minutes - nowMinutes;
        return best.text + '（约 ' + Math.floor(diff / 60) + ' 小时 ' + (diff % 60) + ' 分后）';
      }
      const first = list.map(a => a.alarmTime).sort()[0];
      return '明天 ' + first;
    }
  },
  async mounted() {
    await this.loadProfile();
    await Promise.all([this.load(), this.loadReminders(), alarmStore.load()]);
  },
  methods: {
    switchTab(tab) {
      if (tab === this.activeTab) { return; }
      this.$router.replace({ query: { ...this.$route.query, tab } });
    },
    cronToText,
    async loadReminders() {
      try {
        const res = await api.get('/user/reminders');
        this.data = res.data || {};
        this.reminders = this.data.reminders || [];
        this.tasks = this.data.tasks || [];
      } catch (e) {
        this.reminders = [];
        this.tasks = [];
      }
    },
    toggleRuleEditMode() {
      this.ruleEditMode = !this.ruleEditMode;
      if (!this.ruleEditMode) { this.cancelEditReminder(); }
      this.reminderMessage = '';
    },
    selectReminderForEdit(r) {
      if (this.ruleEditMode && this.editingReminderId !== r.id) {
        this.startEditReminder(r);
      }
    },
    startEditReminder(r) {
      const parts = String(r.repeatRule || '').trim().split(/\s+/);
      let frequency = 'DAILY';
      let weekday = 'MON';
      let monthDay = 1;
      let time = '08:00';
      if (parts.length >= 6) {
        if (/^\d+$/.test(parts[1]) && /^\d+$/.test(parts[2])) {
          time = pad(Number(parts[2])) + ':' + pad(Number(parts[1]));
        }
        const week = parts[5].toUpperCase();
        const weekMap = { '1': 'MON', '2': 'TUE', '3': 'WED', '4': 'THU', '5': 'FRI', '6': 'SAT', '7': 'SUN' };
        if (/^(MON|TUE|WED|THU|FRI|SAT|SUN)$/.test(week) || weekMap[week]) {
          frequency = 'WEEKLY';
          weekday = weekMap[week] || week;
        } else if (/^\d+$/.test(parts[3]) && (parts[4] === '*' || parts[4] === '?')) {
          frequency = 'MONTHLY';
          monthDay = Number(parts[3]);
        }
      }
      this.reminderForm = {
        id: r.id, type: r.type || '吃药', content: r.content || '', frequency,
        weekday, monthDay, time, enabled: r.enabled === 1 ? 1 : 0
      };
      this.editingReminderId = r.id;
      this.reminderError = '';
      this.reminderMessage = '';
    },
    cancelEditReminder() {
      this.editingReminderId = 0;
      this.ruleEditMode = false;
      this.reminderError = '';
    },
    async saveReminder() {
      const f = this.reminderForm;
      if (!f.type.trim() || !f.content.trim()) {
        this.reminderError = '请填写提醒类型和内容';
        return;
      }
      if (!/^([01]\d|2[0-3]):[0-5]\d$/.test(f.time)) {
        this.reminderError = '请选择正确的提醒时间';
        return;
      }
      if (f.frequency === 'MONTHLY' && (!Number.isInteger(f.monthDay) || f.monthDay < 1 || f.monthDay > 31)) {
        this.reminderError = '每月日期请输入 1 到 31';
        return;
      }
      const timeParts = f.time.split(':');
      let repeatRule = '0 ' + Number(timeParts[1]) + ' ' + Number(timeParts[0]) + ' * * ?';
      if (f.frequency === 'WEEKLY') {
        repeatRule = '0 ' + Number(timeParts[1]) + ' ' + Number(timeParts[0]) + ' ? * ' + f.weekday;
      } else if (f.frequency === 'MONTHLY') {
        repeatRule = '0 ' + Number(timeParts[1]) + ' ' + Number(timeParts[0]) + ' ' + f.monthDay + ' * ?';
      }
      this.reminderSaving = true;
      this.reminderError = '';
      try {
        const res = await api.put('/user/reminders', {
          id: f.id, type: f.type.trim(), content: f.content.trim(), repeatRule, enabled: f.enabled
        });
        this.editingReminderId = 0;
        this.ruleEditMode = false;
        this.reminderMessage = res.msg || '提醒规则已保存';
        await this.loadReminders();
      } catch (e) {
        this.reminderError = '保存失败：' + (e.message || '网络异常');
      } finally {
        this.reminderSaving = false;
      }
    },
    async deleteReminder() {
      if (!window.confirm('确定删除这条长期提醒吗？删除后不会再生成新的提醒。')) { return; }
      this.reminderSaving = true;
      this.reminderError = '';
      try {
        const res = await api.del('/user/reminders', { id: this.reminderForm.id });
        this.editingReminderId = 0;
        this.ruleEditMode = false;
        this.reminderMessage = res.msg || '长期提醒规则已删除';
        await this.loadReminders();
      } catch (e) {
        this.reminderError = '删除失败：' + (e.message || '网络异常');
      } finally {
        this.reminderSaving = false;
      }
    },
    toggleTaskEditMode() {
      this.taskEditMode = !this.taskEditMode;
      if (!this.taskEditMode) { this.cancelEditTask(); }
      this.taskMessage = '';
    },
    selectTaskForEdit(t) {
      if (this.taskEditMode && this.editingTaskId !== t.id) {
        this.startEditTask(t);
      }
    },
    startEditTask(t) {
      const raw = String(t.planTime || '');
      const matched = raw.match(/^(\d{4}-\d{2}-\d{2})[T ](\d{2}:\d{2})/);
      const fallback = nowLocalStr();
      const related = this.reminders.find(x => x.id === t.reminderId);
      const medicineName = t.remark && (!related || t.remark !== related.type)
        ? t.remark : (related ? related.content : '');
      this.taskForm = {
        id: t.id,
        date: matched ? matched[1] : fallback.slice(0, 10),
        time: matched ? matched[2] : fallback.slice(11, 16),
        confirmStatus: t.confirmStatus === '已确认' ? '已确认' : '未确认',
        medicineName
      };
      this.editingTaskId = t.id;
      this.taskError = '';
      this.taskMessage = '';
    },
    cancelEditTask() {
      this.editingTaskId = 0;
      this.taskEditMode = false;
      this.taskError = '';
    },
    async saveTask() {
      const f = this.taskForm;
      if (!f.medicineName.trim()) {
        this.taskError = '请填写药品名称';
        return;
      }
      if (!/^([01]\d|2[0-3]):[0-5]\d$/.test(f.time)) {
        this.taskError = '请选择正确的提醒时间';
        return;
      }
      this.taskSaving = true;
      this.taskError = '';
      try {
        const res = await api.put('/user/reminders', {
          taskId: f.id, planTime: f.date + ' ' + f.time + ':00', confirmStatus: f.confirmStatus,
          medicineName: f.medicineName.trim()
        });
        this.editingTaskId = 0;
        this.taskEditMode = false;
        this.taskMessage = res.msg || '今日提醒已保存';
        await this.loadReminders();
      } catch (e) {
        this.taskError = '保存失败：' + (e.message || '网络异常');
      } finally {
        this.taskSaving = false;
      }
    },
    async deleteTask() {
      if (!window.confirm('确定删除这条今日提醒吗？只会删除今天这一条。')) { return; }
      this.taskSaving = true;
      this.taskError = '';
      try {
        const res = await api.del('/user/reminders', { taskId: this.taskForm.id });
        this.editingTaskId = 0;
        this.taskEditMode = false;
        this.taskMessage = res.msg || '今日提醒已删除';
        await this.loadReminders();
      } catch (e) {
        this.taskError = '删除失败：' + (e.message || '网络异常');
      } finally {
        this.taskSaving = false;
      }
    },
    textOf(t) {
      const r = this.reminders.find(x => x.id === t.reminderId);
      if (t.remark && (!r || t.remark !== r.type)) {
        return r ? (r.type + '：' + t.remark) : t.remark;
      }
      return r ? (r.type + '：' + r.content) : ('提醒任务 #' + t.id);
    },
    async confirmTask(t) {
      try {
        const res = await api.post('/user/reminders', { taskId: t.id });
        this.alarmMsg = res.msg || '已确认';
        await this.loadReminders();
      } catch (e) {
        this.alarmMsg = '确认失败：' + (e.message || '网络异常');
      }
    },
    async addAlarm() {
      if (!this.newTime) {
        this.alarmMsg = '请选择闹钟时间';
        return;
      }
      try {
        await api.post('/user/medicine-alarms', { alarmTime: this.newTime, medicineName: this.newName });
        this.alarmMsg = '已添加 ' + this.newTime + ' 吃药闹钟，到点会自动响铃';
        this.newName = '';
        await alarmStore.load();
        notifyAlarmsChanged();
      } catch (e) {
        this.alarmMsg = '添加失败：' + (e.message || '网络异常');
      }
    },
    async toggleAlarm(a) {
      try {
        await api.patch('/user/medicine-alarms', { id: a.id, action: 'toggle' });
        await alarmStore.load();
        notifyAlarmsChanged();
      } catch (e) {
        this.alarmMsg = '操作失败：' + (e.message || '网络异常');
      }
    },
    async removeAlarm(a) {
      if (!window.confirm('确定删除 ' + a.alarmTime + ' 的吃药闹钟吗？')) { return; }
      try {
        await api.del('/user/medicine-alarms', { id: a.id });
        await alarmStore.load();
        notifyAlarmsChanged();
      } catch (e) {
        this.alarmMsg = '删除失败：' + (e.message || '网络异常');
      }
    },
    askNotify() {
      if (!this.notifySupported) { return; }
      window.Notification.requestPermission().then(p => {
        this.notifyPerm = p;
        this.alarmMsg = p === 'granted' ? '已开启浏览器通知' : '未开启浏览器通知，页面内弹窗提醒仍然有效';
      });
    },
    nowLocal() {
      return nowLocalStr();
    },
    resetTime() { this.form.measureTime = this.nowLocal(); },
    ts(s) {
      if (!s) { return Date.now(); }
      const t = new Date(String(s).replace(' ', 'T')).getTime();
      return isNaN(t) ? Date.now() : t;
    },
    shortTime(s) {
      if (!s) { return '—'; }
      return String(s).slice(5, 16);
    },
    valueText(r) {
      if (r.metricType === '血压') {
        return (r.systolic || '-') + '/' + (r.diastolic || '-') + ' mmHg' + (r.pulse ? ' · ' + r.pulse + ' 次/分' : '');
      }
      return (r.glucose == null ? '-' : r.glucose) + ' mmol/L';
    },
    levelText(r) {
      const lv = r.abnormal || 0;
      return lv >= 2 ? '异常' : (lv === 1 ? '偏高' : '正常');
    },
    levelTag(r) {
      const lv = r.abnormal || 0;
      return lv >= 2 ? 'danger' : (lv === 1 ? 'warn' : 'ok');
    },
    dotColor(level) {
      if (level >= 2) { return '#c84e4b'; }
      return level === 1 ? '#d98f34' : '#2c8a68';
    },
    async loadProfile() {
      try {
        const res = await api.get('/user/profile');
        const d = res.data || {};
        this.elders = d.linkedElderly || (d.elderly ? [d.elderly] : []);
        if (this.elders.length) { this.currentElderlyId = this.elders[0].id; }
      } catch (e) {
        this.elders = [];
      }
    },
    async load() {
      this.loadError = '';
      try {
        const params = { days: this.days };
        if (this.currentElderlyId) { params.elderlyId = this.currentElderlyId; }
        const res = await api.get('/user/health-metrics', params);
        const d = res.data || {};
        this.records = d.records || [];
        this.summary = d.summary || {};
        if (d.elderlyId) { this.currentElderlyId = d.elderlyId; }
        this.selected = null;
      } catch (e) {
        this.records = [];
        this.summary = {};
        this.loadError = e.message || '数据加载失败，请稍后重试';
      }
    },
    changeDays(d) { this.days = d; this.load(); },
    async switchElder(id) {
      if (this.currentElderlyId === id) { return; }
      this.currentElderlyId = id;
      await this.load();
    },
    pickReport(kind) {
      const input = kind === 'camera' ? this.$refs.reportCamera : this.$refs.reportFile;
      if (input) { input.click(); }
    },
    clearReport() {
      this.reportPreview = '';
      this.reportImageBase64 = '';
      this.reportBusy = false;
      this.reportError = '';
      this.reportText = '';
      this.reportItems = [];
      this.reportMessage = '';
    },
    async onReportFile(event) {
      const file = event.target.files && event.target.files[0];
      event.target.value = '';
      if (!file) { return; }
      this.clearReport();
      if (!/^image\//.test(file.type)) {
        this.reportError = '请选择 JPG、PNG 等图片文件';
        return;
      }
      if (file.size > 12 * 1024 * 1024) {
        this.reportError = '照片太大了，请选择小于 12MB 的图片';
        return;
      }
      this.reportBusy = true;
      try {
        const image = await this.readReportImage(file);
        this.reportPreview = image;
        this.reportImageBase64 = image;
      } catch (e) {
        this.reportError = e.message || '照片读取失败，请换一张图片';
        this.reportBusy = false;
        return;
      }
      this.reportBusy = false;
      await this.recognizeReport();
    },
    readReportImage(file) {
      return new Promise((resolve, reject) => {
        const reader = new FileReader();
        reader.onerror = () => reject(new Error('照片读取失败，请重新选择'));
        reader.onload = () => {
          const img = new Image();
          img.onerror = () => reject(new Error('图片格式无法读取，请换成 JPG 或 PNG'));
          img.onload = () => {
            try {
              const maxSide = 1800;
              const scale = Math.min(1, maxSide / Math.max(img.width, img.height));
              const canvas = document.createElement('canvas');
              canvas.width = Math.max(1, Math.round(img.width * scale));
              canvas.height = Math.max(1, Math.round(img.height * scale));
              const ctx = canvas.getContext('2d');
              ctx.fillStyle = '#fff';
              ctx.fillRect(0, 0, canvas.width, canvas.height);
              ctx.drawImage(img, 0, 0, canvas.width, canvas.height);
              resolve(canvas.toDataURL('image/jpeg', 0.88));
            } catch (e) {
              reject(new Error('照片处理失败，请重新拍摄或换一张图片'));
            }
          };
          img.src = String(reader.result || '');
        };
        reader.readAsDataURL(file);
      });
    },
    async recognizeReport() {
      if (!this.reportImageBase64 || this.reportBusy) { return; }
      this.reportBusy = true;
      this.reportError = '';
      this.reportText = '';
      this.reportItems = [];
      this.reportMessage = '';
      try {
        const res = await api.post('/user/health-metrics/recognize', {
          imageBase64: this.reportImageBase64
        }, { timeout: 60000 });
        const data = res.data || {};
        this.reportText = data.text || '';
        this.reportItems = Array.isArray(data.items) ? data.items : [];
        this.reportMessage = data.message || '';
      } catch (e) {
        this.reportError = e.message || 'AI 识别失败，请重新拍摄或手动填写';
      } finally {
        this.reportBusy = false;
      }
    },
    fillReport(item) {
      this.switchType(item.metricType);
      if (item.metricType === '血压') {
        this.form.systolic = item.systolic;
        this.form.diastolic = item.diastolic;
        this.form.pulse = item.pulse || '';
      } else {
        this.form.glucose = item.glucose;
      }
      if (!this.form.remark) { this.form.remark = '检查单 AI 识别'; }
      this.formMsg = this.compactForm
        ? '数值已经填好，请检查后点击“确认保存”'
        : '已填入识别结果，请核对数值和测量时间，再点击“保存这条记录”';
      this.formDanger = false;
    },
    switchType(t) {
      this.form.metricType = t;
      this.formMsg = '';
      this.formDanger = false;
    },
    async save() {
      const f = this.form;
      const body = {
        metricType: f.metricType,
        measureTime: (f.measureTime || '').replace('T', ' ') + ':00',
        remark: f.remark
      };
      if (this.currentElderlyId) { body.elderlyId = this.currentElderlyId; }
      if (f.metricType === '血压') {
        body.systolic = Number(f.systolic);
        body.diastolic = Number(f.diastolic);
        if (f.pulse) { body.pulse = Number(f.pulse); }
        if (!body.systolic || !body.diastolic) {
          this.formMsg = '请填写收缩压和舒张压';
          this.formDanger = true;
          return;
        }
      } else {
        body.glucose = Number(f.glucose);
        if (!body.glucose) {
          this.formMsg = '请填写血糖数值';
          this.formDanger = true;
          return;
        }
      }
      this.saving = true;
      this.formMsg = '';
      try {
        const res = await api.post('/user/health-metrics', body);
        const d = res.data || {};
        this.formDanger = (d.abnormal || 0) >= 2;
        this.formMsg = this.formDanger
          ? '记录已保存：' + d.abnormalDesc
          : '记录已保存，趋势图已更新';
        this.form.systolic = '';
        this.form.diastolic = '';
        this.form.pulse = '';
        this.form.glucose = '';
        this.form.remark = '';
        this.resetTime();
        this.clearReport();
        this.chartType = body.metricType;
        await this.load();
      } catch (e) {
        this.formMsg = '保存失败：' + (e.message || '网络异常');
        this.formDanger = true;
      } finally {
        this.saving = false;
      }
    },
    async remove(r) {
      if (!window.confirm('确定删除 ' + this.shortTime(r.measureTime) + ' 的这条记录吗？')) { return; }
      try {
        await api.del('/user/health-metrics', { id: r.id });
        await this.load();
      } catch (e) {
        window.alert('删除失败：' + (e.message || '网络异常'));
      }
    },
    select(p) { this.selected = p; },
    buildChart() {
      const recs = this.chartRecords;
      if (!recs.length) { return null; }
      const W = 760;
      const H = 300;
      const padL = 46;
      const padR = 22;
      const padT = 20;
      const padB = 38;
      const isBp = this.chartType === '血压';

      const now = Date.now();
      const start = now - (this.days - 1) * 86400000;
      const span = Math.max(now - start, 3600000);

      const vals = [];
      recs.forEach(r => {
        if (isBp) {
          if (r.systolic) { vals.push(r.systolic); }
          if (r.diastolic) { vals.push(r.diastolic); }
        } else if (r.glucose) {
          vals.push(r.glucose);
        }
      });
      if (!vals.length) { return null; }
      let min = Math.min.apply(null, vals);
      let max = Math.max.apply(null, vals);
      if (isBp) {
        min = Math.max(40, Math.floor((min - 15) / 10) * 10);
        max = Math.min(240, Math.ceil((max + 15) / 10) * 10);
      } else {
        min = Math.max(1, Math.floor(min - 2));
        max = Math.ceil(max + 2);
      }
      if (max - min < 10) { max = min + 10; }

      const x = t => padL + ((t - start) / span) * (W - padL - padR);
      const y = v => padT + ((max - v) / (max - min)) * (H - padT - padB);

      const yTicks = [];
      const stepCount = 5;
      for (let i = 0; i <= stepCount; i++) {
        const v = min + ((max - min) * i) / stepCount;
        yTicks.push({
          v: Math.round(v),
          y: y(v),
          label: isBp ? String(Math.round(v)) : v.toFixed(1)
        });
      }

      const tickCount = this.days <= 7 ? 7 : 6;
      const xTicks = [];
      for (let i = 0; i < tickCount; i++) {
        const t = start + (span * i) / (tickCount - 1);
        const d = new Date(t);
        xTicks.push({ x: x(t), label: (d.getMonth() + 1) + '/' + d.getDate() });
      }

      const series = [];
      if (isBp) {
        const sysPoints = recs.filter(r => r.systolic).map(r => ({ ...this.pointOf(r, x, y, 'sys'), v: r.systolic, label: r.systolic + '/' + r.diastolic + ' mmHg' }));
        const diaPoints = recs.filter(r => r.diastolic).map(r => ({ ...this.pointOf(r, x, y, 'dia'), v: r.diastolic, label: r.systolic + '/' + r.diastolic + ' mmHg' }));
        series.push({ key: 'sys', name: '收缩压（高压）', color: '#1f7a68', pts: sysPoints.map(p => p.x + ',' + p.y).join(' '), points: sysPoints });
        series.push({ key: 'dia', name: '舒张压（低压）', color: '#5aa0d6', pts: diaPoints.map(p => p.x + ',' + p.y).join(' '), points: diaPoints });
      } else {
        const gPoints = recs.filter(r => r.glucose).map(r => ({ ...this.pointOf(r, x, y, 'g'), v: r.glucose, label: r.glucose + ' mmol/L' }));
        series.push({ key: 'g', name: '血糖', color: '#1f7a68', pts: gPoints.map(p => p.x + ',' + p.y).join(' '), points: gPoints });
      }

      let area = null;
      const first = series[0];
      if (!isBp && first.points.length > 1) {
        area = padL + ',' + (H - padB) + ' '
          + first.points.map(p => p.x + ',' + p.y).join(' ')
          + ' ' + first.points[first.points.length - 1].x + ',' + (H - padB);
      }

      const thresholdValue = isBp ? 140 : 7.8;
      const threshold = thresholdValue >= min && thresholdValue <= max
        ? { y: y(thresholdValue), label: isBp ? '140 偏高线' : '7.8 偏高线' }
        : null;

      return { W, H, padL, padR, padT, padB, series, yTicks, xTicks, area, threshold };
    },
    pointOf(r, x, y, which) {
      const value = which === 'sys' ? r.systolic : (which === 'dia' ? r.diastolic : r.glucose);
      return {
        id: r.id,
        x: x(this.ts(r.measureTime)),
        y: y(value),
        level: r.abnormal || 0,
        time: this.shortTime(r.measureTime),
        desc: r.abnormalDesc || '',
        remark: r.remark || ''
      };
    }
  }
};
</script>

<style scoped>
.hm-head { margin-bottom: 18px; }
.hm-head .muted { margin: 6px 0 0; font-size: 15px; }
.hm-error-text { margin: 0 0 14px; color: #a83d38; }

/* 主功能切换：独立浅色底、双大按钮和明确的当前状态 */
.hm-switch { margin-bottom: 24px; padding: 16px; border: 1px solid #dce9e2; border-radius: 20px; background: linear-gradient(135deg, #f2f8f5, #eaf3ee); }
.hm-switch-label { display: block; margin: 0 0 10px 4px; color: #587067; font-size: 14px; font-weight: 700; }
.hm-main-tabs { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px; }
.hm-main-tabs button {
  display: flex; align-items: center; gap: 12px; min-width: 0; min-height: 84px; padding: 14px 18px;
  border: 2px solid #dce9e2; border-radius: 14px; background: rgba(255, 255, 255, .88);
  color: #4c665b; font-family: inherit; text-align: left; cursor: pointer; transition: all .18s;
}
.hm-main-tabs button:hover { border-color: #75a999; transform: translateY(-1px); }
.hm-main-tabs button:focus-visible { outline: 3px solid rgba(33, 118, 103, .22); outline-offset: 2px; }
.hm-tab-icon {
  flex: 0 0 44px; width: 44px; height: 44px; display: grid; place-items: center; border-radius: 12px;
  background: #e6f1ec; color: #1f6b57; font-size: 19px; font-weight: 800;
}
.hm-tab-copy { flex: 1; min-width: 0; display: flex; flex-direction: column; gap: 5px; }
.hm-tab-copy strong { color: #29473c; font-size: 18px; font-weight: 800; }
.hm-tab-copy small { color: #7b9187; font-size: 12.5px; white-space: nowrap; }
.hm-tab-state { flex: 0 0 auto; padding: 4px 9px; border-radius: 999px; background: #edf4f0; color: #56806f; font-size: 12px; font-weight: 750; }
.hm-main-tabs button.on {
  border-color: #1f6b57; background: linear-gradient(120deg, #1f6b57, #2f8f6a);
  box-shadow: 0 9px 22px rgba(31, 107, 87, .28); color: #fff; transform: translateY(-1px);
}
.hm-main-tabs button.on .hm-tab-icon { background: rgba(255, 255, 255, .22); color: #fff; }
.hm-main-tabs button.on .hm-tab-copy strong { color: #fff; }
.hm-main-tabs button.on .hm-tab-copy small { color: rgba(255, 255, 255, .82); }
.hm-main-tabs button.on .hm-tab-state { background: #fff; color: #1f6b57; }
.hm-main-tabs .medicine-tab:not(.on) .hm-tab-icon { background: #e9f2f8; color: #46789b; }
.hm-main-tabs .medicine-tab:not(.on) .hm-tab-state { background: #edf4f8; color: #527a98; }
.hm-main-tabs .medicine-tab:hover { border-color: #7fa6c2; }
.hm-switch.switch-medicine { border-color: #d7e4ed; background: linear-gradient(135deg, #f4f8fb, #eaf2f7); }
.hm-main-tabs .medicine-tab.on {
  border-color: #487da2; background: linear-gradient(120deg, #477b9f, #5d96b8);
  box-shadow: 0 9px 22px rgba(67, 116, 148, .24);
}
.hm-main-tabs .medicine-tab.on .hm-tab-state { color: #3f7194; }
.hm-tab-panel { min-width: 0; }

.hm-elders { display: flex; align-items: center; gap: 12px; flex-wrap: wrap; padding: 16px 20px; }
.elder-chip {
  padding: 8px 18px; border: 1px solid #dfe8e3; border-radius: 999px; background: #fff;
  color: #37564c; font-size: 15px; font-weight: 700; cursor: pointer;
}
.elder-chip.active { background: #217667; border-color: #217667; color: #fff; }

.hm-grid { display: grid; grid-template-columns: 1fr; gap: 20px; align-items: start; }
.sec-head { display: flex; align-items: center; gap: 10px; }
.sec-head h3 { margin: 0; font-size: 19px; font-weight: 750; color: #20332d; }
.sec-dot { width: 10px; height: 10px; border-radius: 50%; background: #217667; }
.sec-dot.orange { background: #4c82aa; }

.report-ai { display: grid; grid-template-columns: minmax(0, 1fr) auto; align-items: center; gap: 12px 22px; margin-top: 16px; padding: 18px 20px; border: 1px solid #dce8f0; border-radius: 16px; background: linear-gradient(135deg, #f5f9fc, #f8fbfa); }
.report-ai-head { min-width: 0; display: flex; align-items: center; gap: 11px; }
.report-ai-badge { width: 40px; height: 40px; flex: 0 0 auto; display: grid; place-items: center; border-radius: 12px; background: linear-gradient(135deg, #4c82aa, #659cbe); color: #fff; font-size: 15px; font-weight: 800; box-shadow: 0 5px 12px rgba(76, 130, 170, .18); }
.report-ai-head strong { display: block; color: #294638; font-size: 16px; }
.report-ai-head small { display: block; margin-top: 2px; color: #74877f; font-size: 12.5px; line-height: 1.5; }
.report-pick-actions { display: flex; align-items: center; justify-content: flex-end; gap: 9px; flex-wrap: nowrap; margin-top: 0; }
.report-pick { min-height: 40px; padding: 0 15px; border: 1px solid #cddde7; border-radius: 10px; background: #fff; color: #456f8b; font-size: 14px; font-weight: 700; cursor: pointer; }
.report-pick.primary { border-color: #4c82aa; background: #4c82aa; color: #fff; box-shadow: 0 4px 10px rgba(76, 130, 170, .16); }
.report-pick:disabled { opacity: .6; cursor: default; }
.report-pick-actions > span { display: none; }
.report-preview, .report-results, .report-text, .report-message, .report-error { grid-column: 1 / -1; }
.report-preview { display: flex; align-items: center; gap: 14px; margin-top: 13px; padding: 11px; border: 1px solid #e0eae5; border-radius: 12px; background: #fff; }
.report-preview img { width: 108px; height: 96px; flex: 0 0 auto; object-fit: cover; border: 1px solid #e4ebe7; border-radius: 9px; background: #f5f7f6; }
.report-preview-copy { min-width: 0; }
.report-preview-copy strong { display: block; color: #365d50; font-size: 14.5px; }
.report-preview-copy > span { display: block; margin-top: 3px; color: #839189; font-size: 12px; line-height: 1.55; }
.report-preview-actions { display: flex; gap: 12px; margin-top: 7px; }
.report-preview-actions button { padding: 0; border: 0; background: transparent; color: #427d9d; font-size: 12.5px; font-weight: 700; cursor: pointer; }
.report-preview-actions button:last-child { color: #8b9892; }
.report-preview-actions button:disabled { opacity: .5; cursor: default; }
.report-message, .report-error { margin: 11px 0 0; padding: 9px 11px; border-radius: 9px; font-size: 13px; line-height: 1.6; }
.report-message { background: #edf4f8; color: #4b6f84; }
.report-error { background: #fdeeed; color: #b4423e; }
.report-results { margin-top: 13px; }
.report-result-title { display: block; margin-bottom: 8px; color: #597067; font-size: 13px; font-weight: 650; }
.report-result-item { display: flex; align-items: center; gap: 9px; flex-wrap: wrap; padding: 10px 11px; border: 1px solid #dce9e2; border-radius: 11px; background: #fff; }
.report-result-item + .report-result-item { margin-top: 8px; }
.report-result-type { padding: 3px 9px; border-radius: 999px; background: #e7f3ed; color: #2d7659; font-size: 12px; font-weight: 750; }
.report-result-item strong { flex: 1 1 170px; color: #25463b; font-size: 15px; }
.report-result-item button { min-height: 32px; padding: 0 12px; border: 1px solid #2f8968; border-radius: 8px; background: #2f8968; color: #fff; font-size: 12.5px; font-weight: 700; cursor: pointer; }
.report-text { margin-top: 11px; color: #6e8379; font-size: 12.5px; }
.report-text summary { cursor: pointer; font-weight: 650; }
.report-text pre { max-height: 180px; margin: 8px 0 0; padding: 10px; overflow: auto; border-radius: 9px; background: rgba(255,255,255,.85); color: #5c6f66; font-family: inherit; font-size: 12px; line-height: 1.65; white-space: pre-wrap; word-break: break-word; }

.elder-report-simple { display: grid; grid-template-columns: minmax(0, 1fr) auto; align-items: center; gap: 12px 16px; padding: 12px 14px; border: 1px dashed #ccd9d2; border-radius: 12px; background: #fff; }
.elder-report-simple .report-ai-head { gap: 0; }
.elder-report-simple .report-ai-head strong { color: #6f7f78; font-size: 14px; font-weight: 500; }
.elder-report-simple .report-pick-actions { display: block; }
.elder-report-simple .report-pick { width: auto; min-height: 36px; padding: 0 14px; border: 0; border-radius: 8px; background: #edf5f1; color: #4f7768; box-shadow: none; font-size: 13px; font-weight: 650; }
.elder-report-simple .report-preview, .elder-report-simple .report-results, .elder-report-simple .report-text, .elder-report-simple .report-message, .elder-report-simple .report-error { grid-column: 1 / -1; margin-top: 0; }
.elder-entry-panel { margin-top: 14px; padding: 20px 16px 2px; border: 1px solid #e6ece8; border-radius: 14px; background: #fafbf9; }
.elder-entry-head { display: flex; align-items: center; justify-content: space-between; gap: 16px; margin-bottom: 20px; }
.elder-step { margin: 16px 0 10px; color: #294638; font-size: 18px; font-weight: 750; }
.elder-entry-head .elder-step { flex: 1; margin: 0; font-size: 16px; }
.elder-entry-head .type-switch { flex: 0 0 auto; display: inline-flex; gap: 2px; margin: 0; padding: 4px; border-radius: 10px; background: #edf1ee; }
.hm-form .elder-entry-head .type-switch button { flex: 0 0 auto; min-width: 90px; min-height: 38px; padding: 0 18px; border-radius: 8px; font-size: 15px; }
.elder-entry-head .type-switch button:not(.active) { border-color: transparent; background: transparent; color: #7b8983; box-shadow: none; }
.elder-more-toggle { width: 100%; min-height: 42px; margin: 14px 0; border: 1px dashed #c5d3cb; border-radius: 11px; background: #fff; color: #687d73; font-size: 14px; font-weight: 600; cursor: pointer; }
.hm-form .save-metric-btn.wide { min-height: 50px; margin-top: 0; background: #337ab7; box-shadow: 0 6px 14px rgba(51, 122, 183, .18); font-size: 18px; }

.type-switch { display: flex; gap: 10px; margin: 16px 0 18px; }
.type-switch button {
  flex: 1; min-height: 46px; border: 1px solid #dfe8e3; border-radius: 12px; background: #fbfcfb;
  color: #4a6059; font-size: 16px; font-weight: 700; cursor: pointer; transition: all .16s ease;
}
.type-switch button.active { background: #217667; border-color: #217667; color: #fff; box-shadow: 0 6px 16px rgba(33, 118, 103, .2); }
.type-switch .glucose-btn.active { background: #8870a8; border-color: #8870a8; box-shadow: 0 6px 16px rgba(136, 112, 168, .22); }

.field-pair { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 14px; }
.measure-meta { display: grid; grid-template-columns: 1fr 1fr; gap: 14px; }
.field { display: block; margin-bottom: 16px; }
.field span, .field-label { display: block; margin-bottom: 7px; font-weight: 650; color: #41544c; font-size: 15px; }
.time-input { flex: 1; min-width: 0; }
.form-msg { margin: 12px 0 0; padding: 11px 14px; border-radius: 10px; background: #eaf6f1; color: #247657; font-size: 14.5px; font-weight: 650; line-height: 1.6; }
.form-msg.danger { background: #fdeae8; color: #b4423e; }
.last-time { margin: 10px 0 0; }
.hm-form .save-metric-btn { border-color: #397b9f; background: linear-gradient(120deg, #397b9f, #4c91b3); color: #fff; box-shadow: 0 6px 16px rgba(57, 123, 159, .18); }
.hm-form .save-metric-btn:disabled { opacity: .65; }

.metric-grid { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 12px; margin-top: 14px; }
.metric-box { padding: 14px 16px; border-radius: 14px; background: #f7faf8; border: 1px solid #ecf2ef; display: flex; flex-direction: column; gap: 3px; }
.metric-box.alert { background: #fdf2f1; border-color: #f6ddd9; }
.metric-label { font-size: 13.5px; color: #7d8a83; font-weight: 650; }
.metric-value { font-size: 24px; font-weight: 800; color: #1f322b; letter-spacing: -.4px; }
.metric-box.alert .metric-value { color: #b4423e; }
.metric-box small { font-size: 12.5px; }

.abnormal-panel { margin-top: 18px; padding-top: 16px; border-top: 1px dashed #e3ebe7; }
.abnormal-panel h4 { margin: 0 0 10px; font-size: 16px; font-weight: 750; color: #b4423e; }
.abnormal-none { margin: 0; font-size: 14.5px; color: #247657; }
.abnormal-list { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: 10px; }
.abnormal-list li { display: flex; gap: 10px; padding: 11px 13px; border-radius: 12px; background: #fdf3f2; border: 1px solid #f7e2df; }
.alert-dot { flex: 0 0 auto; width: 9px; height: 9px; margin-top: 6px; border-radius: 50%; background: #c84e4b; }
.alert-main { display: flex; flex-direction: column; gap: 3px; min-width: 0; }
.alert-main strong { font-size: 15.5px; color: #8f332f; }
.alert-when { font-size: 12.5px; color: #997f7c; }
.alert-main em { font-style: normal; font-size: 13.5px; color: #a24540; line-height: 1.55; }

.hm-chart-card { margin-top: 20px; }
.chart-head { margin-bottom: 8px; }
.chart-switch { gap: 10px; }
.seg { display: inline-flex; padding: 4px; border-radius: 999px; background: #f1f5f2; gap: 4px; }
.seg button { padding: 7px 16px; border: 0; border-radius: 999px; background: transparent; color: #5c6b64; font-size: 14.5px; font-weight: 700; cursor: pointer; }
.seg button.active { background: #fff; color: #1c6c60; box-shadow: 0 2px 8px rgba(36, 66, 55, .12); }

.chart-wrap { margin-top: 6px; }
.chart-svg { width: 100%; height: auto; display: block; overflow: visible; }
.grid-line { stroke: #eef3f0; stroke-width: 1; }
.axis-text { font-size: 11.5px; fill: #8a9690; }
.threshold-line { stroke: #e0a3a0; stroke-width: 1.4; stroke-dasharray: 6 5; }
.threshold-text { font-size: 11px; fill: #c0706c; }
.series-line { fill: none; stroke-width: 2.4; stroke-linejoin: round; stroke-linecap: round; }
.series-area { fill: rgba(33, 118, 103, .1); }
.dot { stroke: #fff; stroke-width: 1.6; cursor: pointer; transition: r .15s ease; }
.dot:hover { r: 7; }
.dot-halo { fill: rgba(200, 78, 75, .16); }
.dot-label { font-size: 11px; font-weight: 800; }
.dot-label.lv1 { fill: #b8762a; }
.dot-label.lv2 { fill: #b4423e; }

.chart-legend { display: flex; align-items: center; gap: 18px; flex-wrap: wrap; margin-top: 8px; color: #6d7b75; font-size: 13.5px; }
.legend-item { display: inline-flex; align-items: center; gap: 7px; }
.legend-item i { width: 14px; height: 4px; border-radius: 2px; }
.legend-item i.legend-dash { height: 0; width: 16px; border-top: 2px dashed #e0a3a0; border-radius: 0; }

.point-detail { display: flex; flex-wrap: wrap; align-items: center; gap: 8px 16px; margin-top: 14px; padding: 12px 15px; border-radius: 12px; background: #f7faf8; border: 1px solid #eaf1ed; font-size: 14.5px; color: #2b4640; }
.detail-alert { color: #b4423e; font-weight: 650; }

.hm-records { margin-top: 20px; }
.record-list { list-style: none; margin: 12px 0 0; padding: 0; }
.record-item { display: flex; align-items: center; gap: 12px; flex-wrap: wrap; padding: 12px 0; border-bottom: 1px solid #eef3f0; font-size: 14.5px; color: #2b4640; }
.record-item:last-child { border-bottom: 0; padding-bottom: 0; }
.record-item.danger { background: linear-gradient(90deg, rgba(253, 242, 241, .9), rgba(253, 242, 241, 0)); }
.record-time { color: #6d7b75; font-variant-numeric: tabular-nums; }
.record-type { font-weight: 700; color: #217667; }
.record-value { font-weight: 800; }
.record-desc { flex: 1 1 240px; color: #b4423e; font-size: 13.5px; }
.record-by { margin-left: auto; color: #8a9690; font-size: 13px; }
.del-btn { border: 0; background: transparent; color: #a8b3ae; font-size: 13.5px; cursor: pointer; }
.del-btn:hover { color: #c84e4b; }

.rx-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 20px; align-items: stretch; }
.rx-card { margin-bottom: 0; }
.rx-today { grid-column: 1 / -1; }
.rx-grid > .rx-card:not(.rx-today) { padding: 20px; }
.rx-grid > .rx-card:not(.rx-today), .rx-grid > .rx-rules { min-height: 460px; }
.sec-dot.clock { background: #4a7fb5; }
.sec-count { margin-left: auto; padding: 3px 11px; border-radius: 999px; background: #f1f5f2; color: #7d8a83; font-size: 13px; }
.rx-notice { margin-top: 12px; padding: 11px 14px; border-radius: 10px; background: #f0f6fa; border-left: 4px solid #5b8dac; color: #45667c; font-size: 14px; line-height: 1.7; }
.rx-empty { margin: 12px 0 0; }
.rx-desc { margin: 8px 0 14px; line-height: 1.7; }
.rx-list { list-style: none; margin: 10px 0 0; padding: 0; }
.rx-item { display: flex; align-items: center; gap: 12px; flex-wrap: wrap; padding: 12px 0; border-bottom: 1px solid #eef3f0; }
.rx-item:last-child { border-bottom: 0; padding-bottom: 0; }
.rx-item.done { opacity: .68; }
.rx-item.selectable { margin: 6px -8px; padding: 12px 8px; border: 1px dashed #bdd5e3; border-radius: 11px; background: #f8fbfd; cursor: pointer; }
.rx-item.selectable:hover { border-color: #78a7c2; background: #f0f7fb; }
.rx-item.selectable:focus-visible { outline: 3px solid rgba(71, 119, 151, .2); outline-offset: 2px; }
.rx-item.editing { padding: 16px; border: 1px solid #dce8e2; border-radius: 13px; background: #fafcfb; opacity: 1; }
.task-edit-form { width: 100%; }
.task-edit-title { margin: 0 0 15px; color: #22342c; font-size: 16px; font-weight: 700; line-height: 1.6; }
.rx-item .tag.warn { background: #e9f2f8; color: #456f8e; }
.rx-main { flex: 1 1 200px; min-width: 0; display: flex; flex-direction: column; gap: 3px; }
.rx-title { font-size: 15.5px; font-weight: 700; color: #22342c; }
.rx-meta { font-size: 13px; color: #7d8a83; }
.rx-actions { display: flex; align-items: center; gap: 8px; margin-left: auto; }

.alarm-list { display: flex; flex-direction: column; gap: 10px; }
.alarm-chip {
  display: flex; align-items: center; gap: 12px; flex-wrap: wrap;
  padding: 11px 14px; border-radius: 14px;
  background: #f6faf8; border: 1px solid #e6eeea;
}
.alarm-chip.off { opacity: .58; }
.alarm-chip.fired { background: #eef8f2; border-color: #d8ece1; }
.alarm-clock { font-size: 23px; font-weight: 800; color: #1f322b; font-variant-numeric: tabular-nums; letter-spacing: .5px; }
.alarm-name { font-size: 15px; font-weight: 650; color: #3b544c; }
.alarm-chip .tag { margin-left: auto; }
.mini-btn {
  min-height: 32px; padding: 0 12px; border: 1px solid #dbe6e0; border-radius: 9px;
  background: #fff; color: #2b6a5d; font-size: 13px; font-weight: 700; cursor: pointer;
}
.mini-btn:hover { border-color: #217667; }
.mini-btn.danger { color: #b4423e; }
.mini-btn.danger:hover { border-color: #c84e4b; }
.alarm-add { display: flex; gap: 10px; flex-wrap: wrap; margin-top: 14px; }
.alarm-add .alarm-time-input { flex: 0 0 140px; }
.alarm-add .input { flex: 1 1 170px; }
.alarm-add .alarm-save-btn { border-color: #487da2; background: linear-gradient(120deg, #477b9f, #5d96b8); color: #fff; box-shadow: 0 5px 14px rgba(67, 116, 148, .2); }
.alarm-foot { margin-top: 12px; gap: 8px 16px; }
.alarm-msg { margin: 12px 0 0; padding: 10px 14px; border-radius: 10px; background: #eef6f2; color: #247657; font-size: 14px; font-weight: 650; }

.rx-rules { margin: 0; padding: 20px; }
.rule-list { list-style: none; margin: 12px 0 0; padding: 0; }
.rule-item { display: flex; flex-direction: column; align-items: stretch; gap: 12px; padding: 14px 0; border-bottom: 1px solid #eef3f0; font-size: 14.5px; }
.rule-item:last-child { border-bottom: 0; padding-bottom: 0; }
.rule-main { display: flex; align-items: flex-start; gap: 8px 12px; flex-wrap: wrap; }
.rule-type { flex: 0 0 auto; color: #217667; font-weight: 700; }
.rule-content { flex: 1 1 220px; color: #22342c; line-height: 1.65; }
.rule-meta { display: flex; align-items: center; justify-content: space-between; gap: 10px 14px; flex-wrap: wrap; }
.rule-cycle { color: #7d8a83; font-size: 13px; }
.rule-actions { display: flex; align-items: center; justify-content: flex-end; gap: 10px; margin-left: auto; flex-wrap: wrap; }
.rule-actions > * { flex: 0 0 auto; }
.rule-head-actions { display: flex; align-items: center; gap: 10px; margin-left: auto; }
.rule-head-edit { min-width: 58px; }
.rule-edit-tip { margin: 10px 0 0; padding: 9px 12px; border-radius: 9px; background: #eef5f9; color: #4a7894; font-size: 14px; font-weight: 650; }
.rule-item.selectable { margin: 6px -8px; padding: 12px 8px; border: 1px dashed #bdd5e3; border-radius: 11px; background: #f8fbfd; cursor: pointer; }
.rule-item.selectable:hover { border-color: #78a7c2; background: #f0f7fb; }
.rule-item.selectable:focus-visible { outline: 3px solid rgba(71, 119, 151, .2); outline-offset: 2px; }
.rule-edit-btn { min-height: 34px; padding: 0 13px; border: 1px solid #d7e3ec; border-radius: 9px; background: #f4f8fb; color: #477797; font-size: 13px; font-weight: 700; cursor: pointer; }
.rule-edit-btn:hover { border-color: #b8d0df; background: #eaf3f8; }
.rule-message { margin: 10px 0 0; padding: 9px 12px; border-radius: 9px; background: #edf7f1; color: #247657; font-size: 14px; font-weight: 650; }
.rule-item.editing { padding: 16px; border: 1px solid #dce8e2; border-radius: 13px; background: #fafcfb; }
.rule-item.editing + .rule-item { margin-top: 12px; }
.rule-edit-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 13px; }
.rule-edit-form .field { margin: 0; min-width: 0; }
.rule-edit-form .field > span { display: block; margin-bottom: 6px; color: #52675d; font-size: 13px; font-weight: 650; }
.rule-edit-form .input { min-height: 44px; padding: 9px 12px; background: #fff; font-size: 14px; }
.rule-edit-wide { grid-column: 1 / -1; }
textarea.rule-edit-wide, .rule-edit-wide textarea { min-height: 70px; resize: vertical; }
.rule-edit-error { margin: 12px 0 0; color: #b4423e; font-size: 14px; font-weight: 650; }
.rule-edit-actions { display: flex; justify-content: flex-end; flex-wrap: wrap; gap: 10px; margin-top: 15px; }
.rule-edit-actions .btn { min-height: 42px; padding: 0 18px; font-size: 14px; }
.rule-edit-actions .rule-delete-btn { margin-right: auto; background: #fdecea; color: #b4423e; box-shadow: none; }
.rule-edit-actions .rule-delete-btn:hover:not(:disabled) { background: #f9dcd8; box-shadow: none; }
.elder-mode .rule-edit-btn { min-height: 42px; font-size: 15px; }

@media (max-width: 1000px) {
  .rx-grid { grid-template-columns: 1fr; }
  .rx-grid > .rx-card:not(.rx-today), .rx-grid > .rx-rules { min-height: 0; }
  .hm-grid { grid-template-columns: 1fr; }
}
@media (max-width: 760px) {
  .report-ai { grid-template-columns: 1fr; }
  .report-pick-actions { grid-column: 1; grid-row: auto; justify-content: flex-start; flex-wrap: wrap; }
  .field-pair, .measure-meta { grid-template-columns: 1fr; }
  .metric-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .hm-switch { padding: 12px; }
  .hm-main-tabs { gap: 8px; }
  .hm-main-tabs button { min-height: 76px; padding: 11px 12px; gap: 9px; }
  .hm-tab-state { display: none; }
  .rule-edit-grid { grid-template-columns: 1fr; }
  .rule-edit-wide { grid-column: 1; }
}
@media (max-width: 520px) {
  .elder-entry-head { flex-wrap: wrap; }
  .elder-entry-head .type-switch { width: 100%; }
  .hm-form .elder-entry-head .type-switch button { flex: 1; min-width: 0; }
  .metric-grid { grid-template-columns: 1fr; }
  .hm-tab-copy small { display: none; }
  .hm-tab-copy strong { font-size: 16px; }
  .hm-tab-icon { flex-basis: 36px; width: 36px; height: 36px; font-size: 16px; }
}
.elder-mode .hm-main-tabs button { min-height: 96px; }
.elder-mode .hm-tab-icon { flex-basis: 48px; width: 48px; height: 48px; font-size: 21px; }
.elder-mode .hm-tab-copy strong { font-size: 23px; }
.elder-mode .hm-tab-copy small { font-size: 15px; }
.elder-mode .hm-tab-state { font-size: 15px; }
.elder-mode .metric-value { font-size: 29px; }
.elder-mode .alarm-clock { font-size: 30px; }
.elder-mode .alarm-name { font-size: 18px; }
.elder-mode .rx-title { font-size: 19px; }
.elder-mode .rx-meta { font-size: 15px; }
.elder-mode .sec-head h3 { font-size: 23px; }
.elder-mode .type-switch button { min-height: 60px; font-size: 21px; }
.elder-mode .field span, .elder-mode .field-label { font-size: 20px; }
.elder-mode .record-item { font-size: 18px; }
.elder-mode .alert-main strong { font-size: 19px; }
.elder-mode .alert-main em { font-size: 17px; }
</style>
