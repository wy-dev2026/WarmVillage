<template>
  <div class="page">
    <h2 class="page-title">通知公告与政务宣传（含停水停电/社区通知）</h2>

    <div class="card">
      <div class="table-toolbar">
        <div class="flex">
          <el-select v-model="type" placeholder="全部类型" clearable style="width:150px" @change="load">
            <el-option v-for="t in types" :key="t" :label="t" :value="t" />
          </el-select>
          <el-select v-model="statusFilter" placeholder="全部状态" clearable style="width:130px;margin-left:10px" @change="load">
            <el-option label="已发布" value="已发布" />
            <el-option label="草稿" value="草稿" />
            <el-option label="已下架" value="已下架" />
          </el-select>
        </div>
        <div class="flex">
          <el-button type="primary" @click="openCreate">发布公告</el-button>
          <el-button @click="load">刷新</el-button>
        </div>
      </div>
      <el-table :data="filteredList" size="small" stripe>
        <el-table-column prop="id" label="ID" width="65" />
        <el-table-column prop="title" label="标题" min-width="200" />
        <el-table-column label="类型" width="105">
          <template #default="{ row }">
            <el-tag size="small" :type="row.type === '停水停电' ? 'danger' : 'info'">{{ row.type }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="等级" width="80">
          <template #default="{ row }">
            <el-tag size="small" :type="levelTag(row.level)">{{ row.level || '普通' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="生效时间" width="190">
          <template #default="{ row }">
            <span v-if="row.effectiveStart || row.effectiveEnd" class="small">
              {{ row.effectiveStart || '—' }}<br />至 {{ row.effectiveEnd || '—' }}
            </span>
            <span v-else class="muted small">—</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="85">
          <template #default="{ row }">
            <el-tag size="small" :type="row.status === '已发布' ? 'success' : (row.status === '草稿' ? 'warning' : 'info')">{{ row.status || '已发布' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="置顶" width="65">
          <template #default="{ row }">
            <span v-if="row.pinned">是</span><span v-else class="muted">否</span>
          </template>
        </el-table-column>
        <el-table-column prop="issuer" label="发布单位" width="130" />
        <el-table-column prop="createdAt" label="创建时间" width="160" />
        <el-table-column label="操作" width="150" fixed="right">
          <template #default="{ row }">
            <el-button size="small" @click="openEdit(row)">编辑</el-button>
            <el-button size="small" type="danger" @click="remove(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-dialog v-model="dialog" :title="form.id ? '编辑公告' : '发布公告'" width="680px">
      <el-form :model="form" label-width="96px">
        <el-form-item label="标题"><el-input v-model="form.title" maxlength="100" placeholder="例如：3 号楼 2 单元临时停水通知" /></el-form-item>
        <el-row :gutter="12">
          <el-col :span="12">
            <el-form-item label="类型">
              <el-select v-model="form.type" style="width:100%">
                <el-option v-for="t in types" :key="t" :label="t" :value="t" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="等级">
              <el-select v-model="form.level" style="width:100%">
                <el-option label="普通" value="普通" />
                <el-option label="重要" value="重要" />
                <el-option label="紧急" value="紧急" />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="12">
          <el-col :span="12">
            <el-form-item label="生效开始">
              <el-date-picker v-model="form.effectiveStart" type="datetime" format="YYYY-MM-DD HH:mm" value-format="YYYY-MM-DD HH:mm" placeholder="停水停电开始时间" style="width:100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="生效结束">
              <el-date-picker v-model="form.effectiveEnd" type="datetime" format="YYYY-MM-DD HH:mm" value-format="YYYY-MM-DD HH:mm" placeholder="预计恢复/结束时间" style="width:100%" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="12">
          <el-col :span="12">
            <el-form-item label="影响范围">
              <el-input v-model="form.area" maxlength="120" placeholder="如：3 号楼 2 单元" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="发布单位">
              <el-input v-model="form.issuer" maxlength="100" placeholder="如：幸福里社区居委会" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="12">
          <el-col :span="12">
            <el-form-item label="状态">
              <el-select v-model="form.status" style="width:100%">
                <el-option label="已发布" value="已发布" />
                <el-option label="草稿" value="草稿" />
                <el-option label="已下架" value="已下架" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="置顶">
              <el-switch v-model="form.pinned" :active-value="1" :inactive-value="0" active-text="置顶" inactive-text="不置顶" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="12">
          <el-col :span="12">
            <el-form-item label="发布日期">
              <el-date-picker v-model="form.pubDate" type="date" format="YYYY-MM-DD" value-format="YYYY-MM-DD" placeholder="可空，默认今天" style="width:100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="文号">
              <el-input v-model="form.docNo" maxlength="60" placeholder="政策文件文号（可空）" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="封面">
          <el-input v-model="form.cover" placeholder="图片地址（可空）" />
        </el-form-item>
        <el-form-item label="内容">
          <el-input v-model="form.content" type="textarea" :rows="7" maxlength="2000" show-word-limit />
        </el-form-item>
        <p class="muted small" style="margin:0 0 0 96px">停水停电公告请填写生效开始/结束时间与影响范围，居民端顶部会显示紧急提醒横幅与倒计时；结束时间早于当前时间的公告会自动降序并标记“已结束”。</p>
      </el-form>
      <template #footer>
        <el-button @click="dialog = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script>
import api from '../api';

const TYPES = ['停水停电', '社区通知', '政策宣传', '反诈科普', '政策文件'];
const EMPTY = () => ({
  id: 0,
  title: '',
  type: '社区通知',
  level: '普通',
  content: '',
  cover: '',
  issuer: '',
  docNo: '',
  pubDate: '',
  effectiveStart: '',
  effectiveEnd: '',
  area: '',
  pinned: 0,
  status: '已发布'
});

export default {
  data() {
    return {
      list: [],
      type: '',
      statusFilter: '',
      types: TYPES,
      dialog: false,
      saving: false,
      form: EMPTY()
    };
  },
  computed: {
    filteredList() {
      if (!this.statusFilter) { return this.list; }
      return this.list.filter(n => (n.status || '已发布') === this.statusFilter);
    }
  },
  mounted() {
    this.load().then(() => { this.openFromQuery(); });
  },
  methods: {
    openFromQuery() {
      const id = Number(this.$route.query.edit || 0);
      if (!id) { return; }
      const row = this.list.find(n => Number(n.id) === id);
      if (row) { this.openEdit(row); }
    },
    async load() {
      try {
        const res = await api.get('/admin/notices', { type: this.type });
        this.list = res.data || [];
      } catch (e) {
        this.$message.error(e.message || '加载失败');
      }
    },
    levelTag(level) {
      if (level === '紧急') { return 'danger'; }
      if (level === '重要') { return 'warning'; }
      return 'info';
    },
    openCreate() { this.form = EMPTY(); this.dialog = true; },
    openEdit(row) {
      const f = Object.assign(EMPTY(), row);
      f.pinned = Number(row.pinned) ? 1 : 0;
      f.status = row.status || '已发布';
      f.level = row.level || '普通';
      f.type = row.type || '社区通知';
      f.effectiveStart = row.effectiveStart || '';
      f.effectiveEnd = row.effectiveEnd || '';
      f.pubDate = row.pubDate || '';
      this.form = f;
      this.dialog = true;
    },
    async save() {
      if (!String(this.form.title || '').trim()) {
        this.$message.warning('请填写标题');
        return;
      }
      if (this.form.effectiveStart && this.form.effectiveEnd && this.form.effectiveEnd <= this.form.effectiveStart) {
        this.$message.warning('生效结束时间必须晚于开始时间');
        return;
      }
      this.saving = true;
      try {
        const payload = { ...this.form };
        if (!payload.effectiveStart) { payload.effectiveStart = ''; }
        if (!payload.effectiveEnd) { payload.effectiveEnd = ''; }
        if (!payload.pubDate) { payload.pubDate = ''; }
        const res = this.form.id
          ? await api.put('/admin/notices', payload)
          : await api.post('/admin/notices', payload);
        this.$message.success(res.msg);
        this.dialog = false;
        await this.load();
      } catch (e) {
        this.$message.error(e.message || '保存失败');
      } finally {
        this.saving = false;
      }
    },
    async remove(row) {
      try {
        await this.$confirm('确定删除公告「' + row.title + '」？', '提示', { type: 'warning' });
      } catch (e) {
        return;
      }
      try {
        const res = await api.del('/admin/notices', { id: row.id });
        this.$message.success(res.msg);
        await this.load();
      } catch (e) {
        this.$message.error(e.message || '删除失败');
      }
    }
  }
};
</script>
