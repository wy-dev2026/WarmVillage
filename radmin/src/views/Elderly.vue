<template>
  <div class="page">
    <h2 class="page-title">老人档案（网格员录入 / 批量导入 / 家属代填）</h2>
    <div class="card">
      <div class="table-toolbar">
        <div class="flex">
          <el-input v-model="keyword" placeholder="姓名 / 电话 / 地址" clearable style="width:260px"
                    @keyup.enter="load" />
          <el-button @click="load">查询</el-button>
        </div>
        <div class="flex">
          <el-button type="primary" @click="openEdit()">新增档案</el-button>
          <el-button @click="importDialog=true">批量导入</el-button>
        </div>
      </div>
      <el-table :data="list" size="small" stripe>
        <el-table-column prop="id" label="ID" width="60" />
        <el-table-column prop="name" label="姓名" width="90" />
        <el-table-column prop="gender" label="性别" width="60" />
        <el-table-column prop="phone" label="电话" width="130" />
        <el-table-column prop="address" label="地址" />
        <el-table-column prop="healthTags" label="慢病标签" width="150" />
        <el-table-column prop="livingStatus" label="居住状况" width="110" />
        <el-table-column prop="source" label="录入来源" width="110" />
        <el-table-column label="操作" width="235">
          <template #default="{ row }">
            <el-button size="small" type="success" plain @click="openRecords(row)">服务档案</el-button>
            <el-button size="small" @click="openEdit(row)">编辑</el-button>
            <el-button size="small" type="danger" @click="remove(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-dialog v-model="dialog" :title="form.id ? '编辑档案' : '新增档案'" width="560px">
      <el-form :model="form" label-width="90px">
        <el-form-item label="姓名"><el-input v-model="form.name" /></el-form-item>
        <el-form-item label="性别">
          <el-select v-model="form.gender"><el-option label="男" value="男" /><el-option label="女" value="女" /></el-select>
        </el-form-item>
        <el-form-item label="出生日期"><el-date-picker v-model="form.birthDate" type="date" value-format="YYYY-MM-DD" /></el-form-item>
        <el-form-item label="联系电话"><el-input v-model="form.phone" /></el-form-item>
        <el-form-item label="住址"><el-input v-model="form.address" /></el-form-item>
        <el-form-item label="慢病标签"><el-input v-model="form.healthTags" placeholder="高血压,糖尿病" /></el-form-item>
        <el-form-item label="居住状况">
          <el-select v-model="form.livingStatus">
            <el-option label="独居" value="独居" /><el-option label="空巢" value="空巢" />
            <el-option label="与子女同住" value="与子女同住" />
          </el-select>
        </el-form-item>
        <el-form-item label="录入来源">
          <el-select v-model="form.source">
            <el-option label="网格员录入" value="网格员录入" /><el-option label="批量导入" value="批量导入" />
            <el-option label="家属代填" value="家属代填" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialog=false">取消</el-button>
        <el-button type="primary" @click="save">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="importDialog" title="批量导入档案（JSON 数组或 CSV 文件）" width="560px">
      <el-upload ref="uploadRef" :auto-upload="false" :limit="1" :on-change="onFile">
        <el-button>选择文件（CSV / JSON）</el-button>
        <template #tip><span class="muted">列：姓名,性别,出生日期,电话,地址,慢病标签,居住状况</span></template>
      </el-upload>
      <el-divider>或粘贴 JSON</el-divider>
      <el-input v-model="jsonText" type="textarea" :rows="5" placeholder='[{"name":"张三","phone":"138...","address":"..."}]' />
      <template #footer>
        <el-button @click="importDialog=false">关闭</el-button>
        <el-button type="primary" @click="doImport">开始导入</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="recordDialog" :title="recordTitle" width="980px">
      <div v-if="recordLoading" class="rec-loading">正在读取老人服务档案…</div>
      <template v-else-if="records">
        <div class="rec-elder">
          <div class="rec-avatar">{{ (records.elderly.name || '老').slice(0, 1) }}</div>
          <div>
            <b>{{ records.elderly.name }}</b>
            <span class="muted"> {{ records.elderly.gender }}<template v-if="records.elderly.age !== ''"> · {{ records.elderly.age }} 岁</template></span>
            <div class="muted">{{ records.elderly.address }} · {{ records.elderly.phone }}</div>
            <div class="muted">健康状况：{{ records.elderly.healthTags || '未标注' }} · 居住情况：{{ records.elderly.livingStatus || '未标注' }}</div>
          </div>
        </div>
        <div class="rec-stats">
          <div><strong>{{ records.summary.canteenTotal }}</strong><span>食堂助餐记录</span><small>已评价 {{ records.summary.canteenEvaluated }}</small></div>
          <div><strong>{{ records.summary.neighborTotal }}</strong><span>邻里互助求助</span><small>已完成 {{ records.summary.neighborDone }}</small></div>
          <div><strong>{{ records.summary.nursingTotal }}</strong><span>社区养老服务</span><small>已评价 {{ records.summary.nursingEvaluated }}</small></div>
        </div>
        <div class="rec-grid">
          <div class="rec-col">
            <h5>社区食堂 · 助餐记录</h5>
            <div v-if="!records.canteenOrders.length" class="rec-empty">暂无记录</div>
            <div v-for="o in records.canteenOrders" :key="o.id" class="rec-item">
              <div class="rec-item-head">
                <b>{{ o.meal_time }} · {{ o.order_type === 'DELIVERY' ? '送餐上门' : '到店就餐' }}</b>
                <el-tag size="small" :type="o.status === '已评价' ? 'success' : 'info'">{{ o.status }}</el-tag>
              </div>
              <p>{{ o.items_text || '餐品明细见订单' }}</p>
              <small>{{ o.created_at }} · 金额 ¥{{ Number(o.total_amount || 0).toFixed(2) }}</small>
              <p v-if="o.evaluate" class="rec-eval">评价：{{ '★'.repeat(o.rating || 0) }} {{ o.evaluate }}</p>
            </div>
          </div>
          <div class="rec-col">
            <h5>邻里互助 · 求助记录</h5>
            <div v-if="!records.neighborRequests.length" class="rec-empty">暂无记录</div>
            <div v-for="r in records.neighborRequests" :key="r.id" class="rec-item">
              <div class="rec-item-head">
                <b>{{ r.category }} · {{ r.title }}</b>
                <el-tag size="small" :type="r.status === '已完成' ? 'success' : (r.status === '已驳回' ? 'danger' : 'info')">{{ r.status }}</el-tag>
              </div>
              <small>{{ r.created_at }} · {{ r.proxy_type }}<template v-if="r.proxy_by">（{{ r.proxy_by }}）</template></small>
              <p v-if="r.expert_name">服务能人：{{ r.expert_name }}（{{ r.dispatch_type }}）</p>
              <p v-if="r.evaluate" class="rec-eval">评价：{{ '★'.repeat(r.rating || 0) }} {{ r.evaluate }}</p>
            </div>
          </div>
          <div class="rec-col">
            <h5>社区嵌入式养老服务中心 · 服务记录</h5>
            <div v-if="!records.nursingVisits.length" class="rec-empty">暂无记录</div>
            <div v-for="v in records.nursingVisits" :key="v.id" class="rec-item">
              <div class="rec-item-head">
                <b>{{ v.service_name }} · {{ v.serve_mode }}</b>
                <el-tag size="small" :type="v.status === '已评价' ? 'success' : (v.status === '已取消' ? 'danger' : 'info')">{{ v.status }}</el-tag>
              </div>
              <p>服务时间：{{ v.service_date }}<template v-if="v.end_date"> 至 {{ v.end_date }}</template> {{ v.time_slot }}</p>
              <p v-if="v.service_record">签到：{{ v.service_record }}</p>
              <p v-if="v.service_summary">服务小结：{{ v.service_summary }}</p>
              <small>{{ v.created_at }} · 联系人：{{ v.contact_name }}</small>
              <p v-if="v.evaluate" class="rec-eval">评价：{{ '★'.repeat(v.rating || 0) }} {{ v.evaluate }}</p>
            </div>
          </div>
        </div>
      </template>
      <template #footer>
        <el-button @click="recordDialog = false">关闭</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script>
import api from '../api';

export default {
  data() {
    return { list: [], keyword: '', dialog: false, importDialog: false,
             jsonText: '', file: null,
             recordDialog: false, recordLoading: false, records: null, recordName: '',
             form: { name: '', gender: '男', birthDate: '', phone: '', address: '',
                     healthTags: '', livingStatus: '独居', source: '网格员录入' } };
  },
  computed: {
    recordTitle() {
      return '老人服务档案（一人一档 · 三块业务打通）' + (this.recordName ? ' · ' + this.recordName : '');
    }
  },
  mounted() { this.load(); },
  methods: {
    async openRecords(row) {
      this.recordName = row.name || '';
      this.records = null;
      this.recordDialog = true;
      this.recordLoading = true;
      try {
        const res = await api.get('/elderly/records', { elderlyId: row.id });
        this.records = res.data || null;
      } catch (e) {
        this.$message.error(e.message || '读取服务档案失败');
        this.recordDialog = false;
      } finally {
        this.recordLoading = false;
      }
    },
    async load() {
      const res = await api.get('/admin/elderly', { keyword: this.keyword });
      this.list = res.data;
    },
    openEdit(row) {
      if (row) {
        this.form = Object.assign({}, row);
      } else {
        this.form = { name: '', gender: '男', birthDate: '', phone: '', address: '',
                      healthTags: '', livingStatus: '独居', source: '网格员录入' };
      }
      this.dialog = true;
    },
    async save() {
      if (this.form.id) {
        await api.put('/admin/elderly', this.form);
      } else {
        await api.post('/admin/elderly', this.form);
      }
      this.$message.success('已保存');
      this.dialog = false;
      await this.load();
    },
    async remove(row) {
      await this.$confirm('确认删除该档案？相关提醒与事件仍保留。', '提示', { type: 'warning' });
      await api.del('/admin/elderly', { id: row.id });
      this.$message.success('已删除');
      await this.load();
    },
    onFile(fileObj) { this.file = fileObj.raw; },
    async doImport() {
      try {
        let res;
        if (this.file) {
          const fd = new FormData();
          fd.append('file', this.file);
          res = await api.upload('/admin/elderly/import', fd);
        } else {
          res = await api.post('/admin/elderly/import', { list: JSON.parse(this.jsonText || '[]') });
        }
        this.$message.success(res.msg);
        this.importDialog = false;
        this.jsonText = '';
        await this.load();
      } catch (e) {
        this.$message.error(e.message);
      }
    }
  }
};
</script>

<style scoped>
.rec-loading { padding: 30px 0; text-align: center; color: #8795a1; }
.rec-elder { display: flex; gap: 12px; align-items: center; padding: 12px 14px; border-radius: 12px; background: #f3f8f6; border: 1px solid #dbeae4; }
.rec-avatar { flex: 0 0 46px; height: 46px; display: grid; place-items: center; border-radius: 13px; background: #216c60; color: #fff; font-size: 19px; font-weight: 800; }
.rec-elder b { font-size: 16px; color: #24394a; }
.rec-elder .muted { font-size: 12px; line-height: 1.6; }
.rec-stats { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 10px; margin: 12px 0 14px; }
.rec-stats div { padding: 12px 14px; border-radius: 11px; border: 1px solid #e4ece9; background: #fbfcfc; }
.rec-stats strong { display: block; font-size: 24px; line-height: 1.2; color: #216c60; }
.rec-stats span { display: block; font-size: 12px; font-weight: 700; color: #3d5048; }
.rec-stats small { display: block; font-size: 11px; color: #8795a1; margin-top: 2px; }
.rec-grid { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 12px; }
.rec-col h5 { margin: 0 0 8px; padding-bottom: 6px; border-bottom: 1px solid #e6ece9; font-size: 13px; color: #2c4038; }
.rec-empty { padding: 16px 4px; font-size: 12px; color: #9aa7af; text-align: center; }
.rec-item { padding: 9px 10px; border-radius: 10px; border: 1px solid #e6ece9; background: #fcfdfd; margin-bottom: 8px; }
.rec-item-head { display: flex; justify-content: space-between; gap: 6px; align-items: flex-start; }
.rec-item-head b { font-size: 12px; color: #2c4038; line-height: 1.5; }
.rec-item p { margin: 5px 0 0; font-size: 12px; color: #4d5e57; line-height: 1.55; }
.rec-item small { display: block; margin-top: 4px; font-size: 11px; color: #8795a1; line-height: 1.5; }
.rec-eval { color: #9a6527 !important; font-weight: 600; }
</style>
