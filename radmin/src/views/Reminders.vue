<template>
  <div class="page">
    <h2 class="page-title">健康提醒（周期引擎 + 全局语音播报）</h2>
    <div class="card">
      <div class="table-toolbar">
        <span class="muted">周期规则用 Cron 表达式填写（如 0 0 8 * * ? = 每天 8 点），下方规则列表会显示中文含义</span>
        <div class="flex">
          <el-button type="primary" @click="openEdit()">新增提醒规则</el-button>
          <el-button @click="dispatch">立即扫描派发</el-button>
          <el-button @click="loadRules">刷新</el-button>
        </div>
      </div>
      <el-table :data="rules" size="small" stripe>
        <el-table-column prop="id" label="ID" width="60" />
        <el-table-column prop="elderlyId" label="老人ID" width="80" />
        <el-table-column prop="type" label="类型" width="90" />
        <el-table-column prop="content" label="内容" />
        <el-table-column label="周期规则" min-width="200">
          <template #default="{ row }">{{ cronText(row.repeatRule) }}</template>
        </el-table-column>
        <el-table-column prop="nextTriggerTime" label="下次触发" width="160" />
        <el-table-column label="语音" width="70">
          <template #default="{ row }">{{ row.voiceEnabled ? '开' : '关' }}</template>
        </el-table-column>
        <el-table-column label="启用" width="80">
          <template #default="{ row }">
            <el-switch :model-value="row.enabled===1" @change="toggle(row)" />
          </template>
        </el-table-column>
        <el-table-column label="操作" width="150">
          <template #default="{ row }">
            <el-button size="small" @click="openEdit(row)">编辑</el-button>
            <el-button size="small" type="danger" @click="remove(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <div class="card">
      <div class="table-toolbar">
        <h3 style="margin:0">提醒实例（发送成功后后台自动确认，无需人工逐条确认）</h3>
        <el-button size="small" @click="loadTasks">刷新</el-button>
      </div>
      <p class="muted" style="margin:0 0 10px;line-height:1.7">
        提醒短信/语音发送成功后系统自动标记为「已确认」，无需管理员或老人再手动确认；只有推送失败等异常情况才会停留在「未确认」，此时可点「补确认」人工兜底。
        双信号交叉验证：当日「吃药提醒未确认」且「外呼异常（关注/无回应/紧急）」同时成立时，后台会自动生成异常事件通知管理员核实；单独的未确认不会告警。
      </p>
      <el-table :data="tasks" size="small" stripe>
        <el-table-column prop="id" label="ID" width="60" />
        <el-table-column prop="elderlyName" label="老人" width="90" />
        <el-table-column prop="remark" label="类型" width="110" show-overflow-tooltip />
        <el-table-column prop="planTime" label="计划时间" width="160" />
        <el-table-column prop="playStatus" label="播放状态" width="100" />
        <el-table-column prop="confirmStatus" label="确认状态" width="100" />
        <el-table-column label="操作" width="190">
          <template #default="{ row }">
            <template v-if="row.confirmStatus==='未确认'">
              <el-button size="small" @click="confirm(row)">补确认</el-button>
              <el-button size="small" type="warning" @click="hint(row)">家属软提示</el-button>
            </template>
            <span v-else class="muted">自动确认，无需操作</span>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-dialog v-model="dialog" :title="form.id ? '编辑提醒规则' : '新增提醒规则'" width="560px">
      <el-form :model="form" label-width="110px">
        <el-form-item label="老人ID"><el-input-number v-model="form.elderlyId" :min="1" /></el-form-item>
        <el-form-item label="类型">
          <el-select v-model="form.type">
            <el-option label="吃药" value="吃药" /><el-option label="体检" value="体检" />
            <el-option label="疫苗复查" value="疫苗复查" />
          </el-select>
        </el-form-item>
        <el-form-item label="提醒内容"><el-input v-model="form.content" type="textarea" :rows="2" /></el-form-item>
        <el-form-item label="周期规则">
          <div style="width:100%">
            <el-input v-model="form.repeatRule" />
            <div class="muted" style="margin-top:4px">含义：{{ cronText(form.repeatRule) }}</div>
          </div>
        </el-form-item>
        <el-form-item label="生效开始"><el-date-picker v-model="form.effectiveFrom" type="date" value-format="YYYY-MM-DD" /></el-form-item>
        <el-form-item label="生效结束"><el-date-picker v-model="form.effectiveTo" type="date" value-format="YYYY-MM-DD" /></el-form-item>
        <el-form-item label="语音播报"><el-switch v-model="form.voiceEnabled" :active-value="1" :inactive-value="0" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialog=false">取消</el-button>
        <el-button type="primary" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script>
import api from '../api';
import { cronToText } from '../cron';

export default {
  data() {
    return { rules: [], tasks: [], dialog: false,
             form: { elderlyId: 1, type: '吃药', content: '', repeatRule: '0 0 8 * * ?',
                     effectiveFrom: '', effectiveTo: '', voiceEnabled: 1, enabled: 1 } };
  },
  mounted() { this.loadRules(); this.loadTasks(); },
  methods: {
    cronText(expr) { return cronToText(expr) || expr || ''; },
    async loadRules() { this.rules = (await api.get('/admin/reminders')).data; },
    async loadTasks() { this.tasks = (await api.get('/admin/reminders/tasks')).data; },
    openEdit(row) {
      this.form = row ? Object.assign({}, row)
        : { elderlyId: 1, type: '吃药', content: '', repeatRule: '0 0 8 * * ?',
            effectiveFrom: '', effectiveTo: '', voiceEnabled: 1, enabled: 1 };
      this.dialog = true;
    },
    async save() {
      if (this.form.id) { await api.put('/admin/reminders', this.form); }
      else { await api.post('/admin/reminders', this.form); }
      this.$message.success('已保存');
      this.dialog = false;
      await this.loadRules();
    },
    async toggle(row) {
      row.enabled = row.enabled === 1 ? 0 : 1;
      await api.put('/admin/reminders', row);
      await this.loadRules();
    },
    async remove(row) {
      await api.del('/admin/reminders', { id: row.id });
      this.$message.success('已删除');
      await this.loadRules();
    },
    async dispatch() {
      const res = await api.post('/admin/reminders', { action: 'dispatch' });
      this.$message.success(res.msg);
      await Promise.all([this.loadRules(), this.loadTasks()]);
    },
    async confirm(row) {
      try {
        await api.post('/admin/reminders/tasks', { taskId: row.id, action: 'confirm' });
        this.$message.success('已补确认');
        await this.loadTasks();
      } catch (e) {
        this.$message.error('确认失败：' + (e.message || '网络异常'));
      }
    },
    async hint(row) {
      try {
        const res = await api.post('/admin/reminders/tasks', { taskId: row.id });
        this.$message.success(res.msg);
      } catch (e) {
        this.$message.error('发送失败：' + (e.message || '网络异常'));
      }
    }
  }
};
</script>
