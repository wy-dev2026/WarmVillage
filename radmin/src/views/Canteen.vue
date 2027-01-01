<template>
  <div class="page">
    <div class="dashboard-head">
      <div>
        <span class="page-kicker">社区食堂 · 助餐管理</span>
        <h2>菜品、每日菜单与订餐订单</h2>
        <p>维护分类与菜品上下架，编排每日菜单与库存份数，推进订餐订单状态直至评价闭环。</p>
      </div>
      <div class="dashboard-date">助餐补贴仅做宣传，不收集材料</div>
    </div>

    <div class="grid stats-grid">
      <div v-for="(v, k) in counts" :key="k" class="card stat">
        <div class="stat-icon" style="--stat-color:#397a83">餐</div>
        <div>
          <span class="stat-label">{{ k }}</span>
          <span class="num">{{ v }}</span>
        </div>
      </div>
    </div>

    <div class="card">
      <el-tabs v-model="tab">
        <el-tab-pane label="每日菜单与库存" name="menu">
          <div class="table-toolbar">
            <div class="flex">
              <el-date-picker v-model="date" type="date" value-format="YYYY-MM-DD" placeholder="选择菜单日期"
                              :clearable="false" style="width:160px" @change="load" />
              <el-radio-group v-model="mealFilter" size="small">
                <el-radio-button label="全部" value="全部" />
                <el-radio-button label="午餐" value="午餐" />
                <el-radio-button label="晚餐" value="晚餐" />
              </el-radio-group>
            </div>
            <div class="flex">
              <el-select v-model="addForm.dishId" placeholder="选择菜品" filterable style="width:190px">
                <el-option v-for="d in dishes" :key="d.id" :label="d.name + '（' + d.status + '）'" :value="d.id" />
              </el-select>
              <el-select v-model="addForm.mealType" style="width:100px">
                <el-option label="午餐" value="午餐" />
                <el-option label="晚餐" value="晚餐" />
              </el-select>
              <el-input-number v-model="addForm.stock" :min="0" :max="9999" size="small" controls-position="right" style="width:110px" />
              <el-button type="primary" @click="addToMenu">加入菜单</el-button>
            </div>
          </div>

          <el-table :data="filteredMenu" size="small" stripe v-loading="loading">
            <el-table-column prop="dish_id" label="菜品ID" width="70" />
            <el-table-column label="图片" width="86">
              <template #default="{ row }">
                <img v-if="row.image" class="dish-thumb" :src="dishImg(row.image)" alt="" />
                <span v-else class="muted">—</span>
              </template>
            </el-table-column>
            <el-table-column label="菜品" min-width="150">
              <template #default="{ row }">
                <b>{{ row.name }}</b>
                <el-tag v-if="row.dish_status !== '上架'" size="small" type="info" style="margin-left:6px">已下架</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="category_name" label="分类" width="95" />
            <el-table-column prop="meal_type" label="餐次" width="70" />
            <el-table-column label="单价" width="80">
              <template #default="{ row }">¥{{ Number(row.price).toFixed(2) }}</template>
            </el-table-column>
            <el-table-column label="总份数" width="140">
              <template #default="{ row }">
                <el-input-number v-model="row._stock" :min="0" :max="9999" size="small" controls-position="right" style="width:105px" />
              </template>
            </el-table-column>
            <el-table-column label="剩余 / 已售" width="110">
              <template #default="{ row }">
                <b class="stock-remain">{{ row.remaining_stock }}</b>
                <span class="muted"> / {{ Number(row.total_stock) - Number(row.remaining_stock) }}</span>
              </template>
            </el-table-column>
            <el-table-column label="预约名额" width="140">
              <template #default="{ row }">
                <template v-if="row.reserve_enabled">
                  <b class="reserve-on">{{ row.reserve_taken }} / {{ row.reserve_limit }}</b>
                  <span class="muted"> 份</span>
                  <div class="muted reserve-sub">{{ row.pickup_start }} - {{ row.pickup_end }}</div>
                </template>
                <span v-else class="muted">未开启</span>
              </template>
            </el-table-column>
            <el-table-column label="预约截止" width="130">
              <template #default="{ row }">
                <span v-if="row.reserve_enabled">{{ row.reserve_cutoff ? String(row.reserve_cutoff).slice(5, 16) : '—' }}</span>
                <span v-else class="muted">—</span>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="230" fixed="right">
              <template #default="{ row }">
                <el-button size="small" type="primary" link @click="saveStock(row)">保存库存</el-button>
                <el-button size="small" type="warning" link @click="openReserveConfig(row)">预约设置</el-button>
                <el-button size="small" type="danger" link @click="removeMenu(row)">移除</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="菜品与分类" name="dish">
          <div class="cat-bar">
            <span class="muted">菜品分类：</span>
            <el-tag v-for="c in categories" :key="c.id" closable effect="plain" @close="deleteCategory(c)">{{ c.name }}</el-tag>
            <el-input v-model="newCategory" size="small" placeholder="新分类名称" style="width:140px" />
            <el-button size="small" @click="addCategory">新增分类</el-button>
            <span style="flex:1"></span>
            <el-button type="primary" @click="openDish()">新增菜品</el-button>
          </div>
          <el-table :data="dishes" size="small" stripe>
            <el-table-column prop="id" label="ID" width="60" />
            <el-table-column label="图标" width="62">
              <template #default="{ row }"><span class="dish-ico">{{ row.icon }}</span></template>
            </el-table-column>
            <el-table-column label="图片" width="86">
              <template #default="{ row }">
                <img v-if="row.image" class="dish-thumb" :src="dishImg(row.image)" alt="" />
                <span v-else class="muted">—</span>
              </template>
            </el-table-column>
            <el-table-column prop="name" label="菜品名称" min-width="130" />
            <el-table-column prop="category_name" label="分类" width="95" />
            <el-table-column prop="tags" label="标签" min-width="130" />
            <el-table-column label="价格" width="90">
              <template #default="{ row }">¥{{ Number(row.price).toFixed(2) }}/{{ row.unit }}</template>
            </el-table-column>
            <el-table-column prop="description" label="说明" min-width="200" show-overflow-tooltip />
            <el-table-column label="状态" width="80">
              <template #default="{ row }">
                <el-tag :type="row.status === '上架' ? 'success' : 'info'" size="small">{{ row.status }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="150" fixed="right">
              <template #default="{ row }">
                <el-button link type="primary" size="small" @click="openDish(row)">编辑</el-button>
                <el-button link :type="row.status === '上架' ? 'warning' : 'success'" size="small" @click="toggleDish(row)">
                  {{ row.status === '上架' ? '下架' : '上架' }}
                </el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="订餐订单" name="order">
          <div class="table-toolbar">
            <div class="flex">
              <el-select v-model="orderStatus" placeholder="全部状态" clearable style="width:140px" @change="load">
                <el-option v-for="s in statusList" :key="s" :label="s" :value="s" />
              </el-select>
            </div>
            <el-button @click="load">刷新</el-button>
          </div>
          <el-table :data="orders" size="small" stripe v-loading="loading">
            <el-table-column prop="order_no" label="订单号" width="170" />
            <el-table-column label="就餐人" width="110">
              <template #default="{ row }">
                <b>{{ row.eater_name }}</b>
                <span v-if="row.elderly_id" class="muted"> · 代订</span>
              </template>
            </el-table-column>
            <el-table-column label="方式" width="85">
              <template #default="{ row }">
                <el-tag size="small" :type="row.order_type === 'DELIVERY' ? 'warning' : 'success'" effect="plain">
                  {{ row.order_type === 'DELIVERY' ? '送餐上门' : '到店就餐' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="餐次 / 时段" width="150">
              <template #default="{ row }">{{ row.meal_time }} {{ row.slot_time }}</template>
            </el-table-column>
            <el-table-column label="菜品" min-width="200">
              <template #default="{ row }">
                <span v-for="it in row.items" :key="it.id" class="order-item">{{ it.dish_name }}×{{ it.quantity }}</span>
              </template>
            </el-table-column>
            <el-table-column label="金额" width="80">
              <template #default="{ row }">¥{{ Number(row.total_amount).toFixed(2) }}</template>
            </el-table-column>
            <el-table-column label="支付" width="90">
              <template #default="{ row }">
                <el-tag size="small" :type="row.pay_status === '已支付' ? 'success' : 'warning'">{{ row.pay_status }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="状态" width="90">
              <template #default="{ row }">
                <el-tag size="small" :type="statusType(row.status)">{{ row.status }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="created_at" label="下单时间" width="150" />
            <el-table-column label="操作" width="140" fixed="right">
              <template #default="{ row }">
                <el-button v-if="nextLabel(row)" size="small" type="primary" @click="advance(row)">{{ nextLabel(row) }}</el-button>
                <span v-else class="muted">—</span>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="预约管理" name="reserve">
          <div class="table-toolbar">
            <div class="flex">
              <el-date-picker v-model="date" type="date" value-format="YYYY-MM-DD" placeholder="取餐日期"
                              :clearable="false" style="width:150px" @change="load" />
              <el-select v-model="reserveStatus" placeholder="全部状态" clearable style="width:130px" @change="load">
                <el-option v-for="s in reserveStatusList" :key="s" :label="s" :value="s" />
              </el-select>
              <el-button @click="load">刷新</el-button>
            </div>
            <div class="flex">
              <el-input v-model="verifyCode" size="small" maxlength="6" placeholder="输入6位取餐码"
                        style="width:150px" @keyup.enter="verifyByCode" />
              <el-button type="primary" @click="verifyByCode">核销取餐码</el-button>
            </div>
          </div>

          <div class="reserve-stats">
            <div class="reserve-stat"><span>待取餐</span><b>{{ reserveStats['已预约'] || 0 }}</b></div>
            <div class="reserve-stat ok"><span>已核销</span><b>{{ reserveStats['已核销'] || 0 }}</b></div>
            <div class="reserve-stat warn"><span>已爽约</span><b>{{ reserveStats['已爽约'] || 0 }}</b></div>
            <div class="reserve-stat"><span>已取消</span><b>{{ reserveStats['已取消'] || 0 }}</b></div>
            <div class="reserve-stat"><span>爽约率</span><b>{{ reserveStats['爽约率'] || 0 }}%</b></div>
          </div>

          <el-table :data="reservations" size="small" stripe v-loading="loading">
            <el-table-column prop="reservation_no" label="预约号" width="170" />
            <el-table-column label="取餐码" width="100">
              <template #default="{ row }">
                <b v-if="row.status === '已预约'" class="reserve-code">{{ row.verify_code }}</b>
                <span v-else class="muted">{{ row.verify_code }}</span>
              </template>
            </el-table-column>
            <el-table-column label="取餐人" width="120">
              <template #default="{ row }">
                <b>{{ row.eater_name }}</b>
                <div class="muted" v-if="row.account_real_name || row.account_name">
                  预约人：{{ row.account_real_name || row.account_name }}
                </div>
              </template>
            </el-table-column>
            <el-table-column label="菜品" min-width="170">
              <template #default="{ row }">
                <b>{{ row.dish_name }}</b> × {{ row.qty }}
                <span class="muted">（{{ row.meal_type }}）</span>
              </template>
            </el-table-column>
            <el-table-column label="金额" width="85">
              <template #default="{ row }">¥{{ Number(row.amount).toFixed(2) }}</template>
            </el-table-column>
            <el-table-column label="取餐日期 / 时段" width="160">
              <template #default="{ row }">{{ row.menu_date }} {{ row.pickup_start }}-{{ row.pickup_end }}</template>
            </el-table-column>
            <el-table-column label="状态" width="90">
              <template #default="{ row }">
                <el-tag size="small" :type="reserveTagType(row.status)">{{ row.status }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="预约时间" width="150">
              <template #default="{ row }">{{ row.created_at }}</template>
            </el-table-column>
            <el-table-column label="操作" width="150" fixed="right">
              <template #default="{ row }">
                <template v-if="row.status === '已预约'">
                  <el-button size="small" type="primary" link @click="verifyReservation(row)">核销</el-button>
                  <el-button size="small" type="danger" link @click="cancelReservation(row)">取消预约</el-button>
                </template>
                <span v-else class="muted">—</span>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>
      </el-tabs>
    </div>

    <el-dialog v-model="reserveDialog" :title="'预约设置 · ' + reserveForm.dishName" width="540px">
      <el-form label-width="110px">
        <el-form-item label="开放预约">
          <el-switch v-model="reserveForm.reserveEnabled" active-text="开放" inactive-text="关闭" />
        </el-form-item>
        <template v-if="reserveForm.reserveEnabled">
          <el-form-item label="预约总份数">
            <el-input-number v-model="reserveForm.reserveLimit" :min="reserveForm.taken" :max="9999" />
            <span class="muted" style="margin-left:10px">已预约 {{ reserveForm.taken }} 份，先到先得</span>
          </el-form-item>
          <el-form-item label="预约截止时间">
            <el-date-picker v-model="reserveForm.reserveCutoff" type="datetime"
                            value-format="YYYY-MM-DD HH:mm:ss" format="YYYY-MM-DD HH:mm"
                            placeholder="超过该时间不能预约" style="width:100%" />
          </el-form-item>
          <el-form-item label="取餐开始时间">
            <el-time-picker v-model="reserveForm.pickupStart" value-format="HH:mm" format="HH:mm"
                            :clearable="false" placeholder="开始时间" style="width:150px" />
          </el-form-item>
          <el-form-item label="取餐结束时间">
            <el-time-picker v-model="reserveForm.pickupEnd" value-format="HH:mm" format="HH:mm"
                            :clearable="false" placeholder="结束时间" style="width:150px" />
            <span class="muted" style="margin-left:10px">超过结束未核销自动记爽约</span>
          </el-form-item>
        </template>
        <p class="muted" style="margin:0 0 0 110px;line-height:1.65">
          预约份数会同步占用库存；取消预约会退回名额与库存；超过取餐结束时间仍未核销的预约会自动标记为爽约。
        </p>
      </el-form>
      <template #footer>
        <el-button @click="reserveDialog = false">取消</el-button>
        <el-button type="primary" @click="saveReserveConfig">保存设置</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="dialog" :title="form.id ? '编辑菜品' : '新增菜品'" width="560px">
      <el-form :model="form" label-width="88px">
        <el-form-item label="菜品分类">
          <el-select v-model="form.categoryId" placeholder="请选择分类" style="width:100%">
            <el-option v-for="c in categories" :key="c.id" :label="c.name" :value="c.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="菜品名称"><el-input v-model="form.name" maxlength="100" /></el-form-item>
        <el-form-item label="图标文字"><el-input v-model="form.icon" maxlength="2" placeholder="1-2 个字，如：鱼、汤" /></el-form-item>
        <el-form-item label="菜品图片"><el-input v-model="form.image" maxlength="255" placeholder="如：img/canteen/dish-01.jpg 或图片外链" /></el-form-item>
        <el-form-item label="价格">
          <el-input-number v-model="form.price" :min="0" :max="9999" :precision="2" :step="1" />
          <el-input v-model="form.unit" placeholder="单位：份" style="width:90px;margin-left:8px" />
        </el-form-item>
        <el-form-item label="标签"><el-input v-model="form.tags" placeholder="少盐,软烂,低糖（逗号分隔）" /></el-form-item>
        <el-form-item label="菜品说明"><el-input v-model="form.description" type="textarea" :rows="2" maxlength="300" /></el-form-item>
        <el-form-item label="状态">
          <el-radio-group v-model="form.status">
            <el-radio label="上架" value="上架" />
            <el-radio label="下架" value="下架" />
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialog = false">取消</el-button>
        <el-button type="primary" @click="saveDish">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script>
import api from '../api';

const STATUS_LIST = ['已下单', '备餐中', '配送中', '已送达', '已评价'];

function todayStr() {
  const d = new Date();
  return d.getFullYear() + '-' + String(d.getMonth() + 1).padStart(2, '0') + '-' + String(d.getDate()).padStart(2, '0');
}

export default {
  data() {
    return {
      loading: false,
      tab: 'menu',
      date: todayStr(),
      mealFilter: '全部',
      menu: [],
      categories: [],
      dishes: [],
      orders: [],
      counts: {},
      orderStatus: '',
      statusList: STATUS_LIST,
      reservations: [],
      reserveStats: {},
      reserveStatus: '',
      reserveStatusList: ['已预约', '已核销', '已取消', '已爽约'],
      verifyCode: '',
      reserveDialog: false,
      reserveForm: {
        id: 0, dishId: 0, dishName: '', taken: 0,
        reserveEnabled: false, reserveLimit: 10,
        reserveCutoff: '', pickupStart: '11:00', pickupEnd: '12:30'
      },
      newCategory: '',
      addForm: { dishId: null, mealType: '午餐', stock: 20 },
      dialog: false,
      form: { id: 0, categoryId: null, name: '', icon: '餐', image: '', price: 0, unit: '份', tags: '', description: '', status: '上架' }
    };
  },
  computed: {
    filteredMenu() {
      if (this.mealFilter === '全部') { return this.menu; }
      return this.menu.filter(m => m.meal_type === this.mealFilter);
    }
  },
  mounted() {
    this.load();
  },
  methods: {
    async load() {
      this.loading = true;
      try {
        const res = await api.get('/admin/canteen/overview', {
          date: this.date, status: this.orderStatus, reserveStatus: this.reserveStatus
        });
        const d = res.data || {};
        this.menu = (d.menu || []).map(m => ({ ...m, _stock: Number(m.total_stock) }));
        this.categories = d.categories || [];
        this.dishes = d.dishes || [];
        this.orders = d.orders || [];
        this.counts = d.counts || {};
        this.reservations = d.reservations || [];
        this.reserveStats = d.reserveStats || {};
        if (!this.addForm.dishId && this.dishes.length) {
          const first = this.dishes.find(x => x.status === '上架');
          if (first) { this.addForm.dishId = first.id; }
        }
      } catch (e) {
        this.$message.error(e.message);
      } finally {
        this.loading = false;
      }
    },
    dishImg(image) {
      if (!image) { return ''; }
      if (/^https?:\/\//i.test(image) || image.startsWith('/')) { return image; }
      // 开发服务器（8081）与居民端不同端口，经 devServer 代理到 Tomcat 取图
      if (process.env.NODE_ENV !== 'production') { return '/WarmVillage/ruser/' + image; }
      // 生产环境按当前上下文定位同级 ruser 目录（/WarmVillage/radmin/ → /WarmVillage/ruser/）
      const m = window.location.pathname.match(/^(.*?\/)(radmin|ruser)\//);
      return m ? (m[1] + 'ruser/' + image) : ('/WarmVillage/ruser/' + image);
    },
    statusType(s) {
      if (s === '已评价' || s === '已送达') { return 'success'; }
      if (s === '配送中' || s === '备餐中') { return 'warning'; }
      return 'primary';
    },
    async addCategory() {
      const name = (this.newCategory || '').trim();
      if (!name) { this.$message.warning('请填写分类名称'); return; }
      try {
        await api.post('/admin/canteen/action', { action: 'category/add', name, sortNo: this.categories.length + 1 });
        this.newCategory = '';
        this.$message.success('分类已添加');
        await this.load();
      } catch (e) { this.$message.error(e.message); }
    },
    async deleteCategory(c) {
      try {
        await this.$confirm('确定删除分类「' + c.name + '」？', '提示', { type: 'warning' });
        await api.post('/admin/canteen/action', { action: 'category/delete', id: c.id });
        this.$message.success('分类已删除');
        await this.load();
      } catch (e) {
        if (e !== 'cancel' && e !== 'close') { this.$message.error(e.message || '操作失败'); }
      }
    },
    openDish(row) {
      if (row) {
        this.form = {
          id: row.id, categoryId: row.category_id, name: row.name, icon: row.icon, image: row.image || '', price: Number(row.price),
          unit: row.unit, tags: row.tags || '', description: row.description || '', status: row.status
        };
      } else {
        this.form = {
          id: 0, categoryId: this.categories.length ? this.categories[0].id : null, name: '', icon: '餐', image: '', price: 0,
          unit: '份', tags: '', description: '', status: '上架'
        };
      }
      this.dialog = true;
    },
    async saveDish() {
      if (!this.form.categoryId) { this.$message.warning('请选择菜品分类'); return; }
      if (!String(this.form.name || '').trim()) { this.$message.warning('请填写菜品名称'); return; }
      try {
        await api.post('/admin/canteen/action', { action: 'dish/save', ...this.form });
        this.$message.success('已保存');
        this.dialog = false;
        await this.load();
      } catch (e) { this.$message.error(e.message); }
    },
    async toggleDish(row) {
      const status = row.status === '上架' ? '下架' : '上架';
      try {
        await api.post('/admin/canteen/action', { action: 'dish/status', id: row.id, status });
        this.$message.success('菜品已' + status);
        await this.load();
      } catch (e) { this.$message.error(e.message); }
    },
    async addToMenu() {
      if (!this.addForm.dishId) { this.$message.warning('请选择菜品'); return; }
      try {
        await api.post('/admin/canteen/action', {
          action: 'menu/save', dishId: this.addForm.dishId, date: this.date,
          mealType: this.addForm.mealType, stock: this.addForm.stock
        });
        this.$message.success('已加入 ' + this.date + ' ' + this.addForm.mealType + ' 菜单');
        await this.load();
      } catch (e) { this.$message.error(e.message); }
    },
    async saveStock(row) {
      try {
        const res = await api.post('/admin/canteen/action', { action: 'menu/stock', id: row.id, stock: row._stock });
        this.$message.success(res.msg || '库存已更新');
        await this.load();
      } catch (e) { this.$message.error(e.message); }
    },
    async removeMenu(row) {
      try {
        await this.$confirm('确定把「' + row.name + '」从 ' + this.date + ' ' + row.meal_type + ' 菜单移除？', '提示', { type: 'warning' });
        await api.post('/admin/canteen/action', { action: 'menu/delete', id: row.id });
        this.$message.success('已移除');
        await this.load();
      } catch (e) {
        if (e !== 'cancel' && e !== 'close') { this.$message.error(e.message || '操作失败'); }
      }
    },
    openReserveConfig(row) {
      this.reserveForm = {
        id: row.id,
        dishId: row.dish_id,
        dishName: row.name + '（' + row.menu_date + ' ' + row.meal_type + '）',
        taken: Number(row.reserve_taken || 0),
        reserveEnabled: !!row.reserve_enabled,
        reserveLimit: Math.max(1, Number(row.reserve_limit || 0), Number(row.reserve_taken || 0)),
        reserveCutoff: row.reserve_cutoff || '',
        pickupStart: row.pickup_start || '11:00',
        pickupEnd: row.pickup_end || '12:30'
      };
      this.reserveDialog = true;
    },
    async saveReserveConfig() {
      const f = this.reserveForm;
      if (f.reserveEnabled) {
        if (!f.reserveLimit || f.reserveLimit < 1) { this.$message.warning('请填写预约总份数'); return; }
        if (!f.reserveCutoff) { this.$message.warning('请选择预约截止时间'); return; }
        if (!f.pickupStart || !f.pickupEnd) { this.$message.warning('请选择取餐开始和结束时间'); return; }
        if (f.pickupStart >= f.pickupEnd) { this.$message.warning('取餐结束时间必须晚于开始时间'); return; }
      }
      try {
        const res = await api.post('/admin/canteen/action', {
          action: 'menu/reserve', id: f.id,
          reserveEnabled: f.reserveEnabled, reserveLimit: f.reserveLimit,
          reserveCutoff: f.reserveCutoff, pickupStart: f.pickupStart, pickupEnd: f.pickupEnd
        });
        this.$message.success(res.msg || '预约设置已保存');
        this.reserveDialog = false;
        await this.load();
      } catch (e) { this.$message.error(e.message); }
    },
    reserveTagType(s) {
      if (s === '已核销') { return 'success'; }
      if (s === '已爽约') { return 'danger'; }
      if (s === '已预约') { return 'primary'; }
      return 'info';
    },
    async verifyReservation(row) {
      try {
        const res = await api.post('/admin/canteen/action', { action: 'reserve/verify', id: row.id, date: this.date });
        this.$message.success((res.data && res.data.message) || res.msg || '核销成功');
        this.verifyCode = '';
        await this.load();
      } catch (e) { this.$message.error(e.message); }
    },
    async verifyByCode() {
      const code = String(this.verifyCode || '').trim();
      if (!/^\d{6}$/.test(code)) { this.$message.warning('请输入 6 位取餐码'); return; }
      try {
        const res = await api.post('/admin/canteen/action', { action: 'reserve/verify', code, date: this.date });
        this.$message.success((res.data && res.data.message) || res.msg || '核销成功');
        this.verifyCode = '';
        await this.load();
      } catch (e) { this.$message.error(e.message); }
    },
    async cancelReservation(row) {
      try {
        await this.$confirm('确定取消「' + row.eater_name + '」的预约「' + row.dish_name + ' × ' + row.qty + '」吗？名额与库存会退回。',
          '取消预约', { type: 'warning' });
        const res = await api.post('/admin/canteen/action', { action: 'reserve/cancel', id: row.id });
        this.$message.success(res.msg || '预约已取消');
        await this.load();
      } catch (e) {
        if (e !== 'cancel' && e !== 'close') { this.$message.error(e.message || '操作失败'); }
      }
    },
    nextLabel(row) {
      if (row.status === '已下单') { return '开始备餐'; }
      if (row.status === '备餐中') { return row.order_type === 'DELIVERY' ? '开始配送' : '标记送达'; }
      if (row.status === '配送中') { return '标记送达'; }
      return '';
    },
    async advance(row) {
      try {
        const res = await api.post('/admin/canteen/action', { action: 'order/advance', id: row.id });
        this.$message.success(res.msg || '已推进');
        await this.load();
      } catch (e) { this.$message.error(e.message); }
    }
  }
};
</script>

<style scoped>
.cat-bar { display: flex; align-items: center; flex-wrap: wrap; gap: 8px; margin-bottom: 14px; }
.dish-ico { display: inline-grid; place-items: center; width: 30px; height: 30px; border-radius: 9px; background: #fdf0e2; color: #b3702a; font-weight: 800; }
.dish-thumb { width: 56px; height: 38px; object-fit: cover; border-radius: 7px; display: block; }
.order-item { display: inline-block; margin: 2px 4px 2px 0; padding: 2px 7px; border-radius: 6px; background: #f2f7f4; color: #3f5a4f; font-size: 12px; }
.stock-remain { color: #23705c; }
.reserve-on { color: #b26a1f; }
.reserve-sub { font-size: 11.5px; line-height: 1.5; margin-top: 2px; }
.reserve-code { font-size: 16px; letter-spacing: 2px; color: #1f6b57; font-family: ui-monospace, Consolas, monospace; }
.reserve-stats { display: flex; flex-wrap: wrap; gap: 10px; margin-bottom: 12px; }
.reserve-stat {
  flex: 1; min-width: 104px; padding: 10px 14px; border: 1px solid #e6eee9; border-radius: 10px;
  background: #f7fbf9; display: flex; flex-direction: column; gap: 2px;
}
.reserve-stat span { font-size: 12px; color: #7a8c83; }
.reserve-stat b { font-size: 21px; color: #2b5a4b; }
.reserve-stat.ok b { color: #23705c; }
.reserve-stat.warn b { color: #b4423e; }
</style>
