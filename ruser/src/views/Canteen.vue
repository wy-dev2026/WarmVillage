<template>
  <div class="page canteen-page">
    <header class="ct-hero">
      <div class="ct-hero-text">
        <span class="ct-kicker">社区食堂 · 营养助餐</span>
        <h2>家门口的热乎饭</h2>
        <p>每日新鲜备餐，软烂少盐，可到店就餐，也可送餐上门；老人可自己订，家属也能帮父母订。</p>
      </div>
      <div class="ct-hero-side">
        <span class="ct-date">{{ menu.date || '今日' }} · 每日菜单</span>
        <span class="ct-subsidy">助餐补贴宣传：高龄老人助餐补贴按政策享受，<b>无需提交任何材料</b></span>
      </div>
    </header>

    <div v-if="toast.text" class="ct-toast" :class="toast.type">{{ toast.text }}</div>

    <div class="ct-grid">
      <section class="ct-menu">
        <div class="card">
          <div class="between ct-menu-head">
            <div>
              <span class="ct-section-kicker">今日菜单</span>
              <h3 class="ct-section-title">选点可口的饭菜</h3>
            </div>
            <div class="ct-meal-tabs">
              <button v-for="m in mealTypes" :key="m" type="button" class="ct-meal-tab"
                      :class="{ on: activeMeal === m }" @click="switchMeal(m)">{{ m }}</button>
            </div>
          </div>

          <div class="ct-cats">
            <button type="button" class="ct-cat" :class="{ on: activeCategory === 0 }" @click="activeCategory = 0">全部</button>
            <button v-for="c in menu.categories" :key="c.id" type="button" class="ct-cat"
                    :class="{ on: activeCategory === c.id }" @click="activeCategory = c.id">{{ c.name }}</button>
          </div>

          <div v-if="loading" class="ct-empty">正在加载今日菜单…</div>
          <div v-else-if="!visibleDishes.length" class="ct-empty">
            今日{{ activeMeal }}暂未发布菜单，请切换餐次或稍后再来看看。
          </div>
          <div v-else class="ct-dish-grid">
            <article v-for="d in visibleDishes" :key="d.id" class="dish-card" :class="{ soldout: d.remaining_stock <= 0 }">
              <div class="dish-cover">
                <img v-if="d.image" :src="d.image" :alt="d.name" loading="lazy" />
                <span v-else class="dish-icon" aria-hidden="true">{{ d.icon || '餐' }}</span>
                <span class="dish-cat-badge">{{ d.category_name }}</span>
                <span v-if="isReserveOn(d) && d.remaining_stock > 0" class="dish-reserve-badge">可预约</span>
                <span v-if="d.remaining_stock <= 0" class="dish-soldout">已售罄</span>
              </div>
              <div class="dish-content">
                <div class="dish-top">
                  <div class="dish-title">
                    <strong>{{ d.name }}</strong>
                    <span class="dish-cat">{{ d.category_name }} · {{ d.meal_type }}</span>
                  </div>
                  <span class="dish-price">¥{{ money(d.price) }}<small>/{{ d.unit || '份' }}</small></span>
                </div>
                <p class="dish-desc">{{ d.description || '当日新鲜制作' }}</p>
                <div class="dish-foot">
                  <div class="dish-tags">
                    <span v-for="t in tagList(d.tags)" :key="t" class="dish-tag">{{ t }}</span>
                  </div>
                  <div class="dish-op">
                    <template v-if="qtyOf(d.id) > 0">
                      <button type="button" class="step-btn" @click="changeQty(d, -1)">－</button>
                      <b class="step-num">{{ qtyOf(d.id) }}</b>
                      <button type="button" class="step-btn" :disabled="qtyOf(d.id) >= d.remaining_stock" @click="changeQty(d, 1)">＋</button>
                    </template>
                    <button v-else type="button" class="add-btn" :disabled="d.remaining_stock <= 0" @click="changeQty(d, 1)">
                      {{ d.remaining_stock <= 0 ? '已售罄' : '加入餐盘' }}
                    </button>
                  </div>
                </div>
                <div class="dish-stock">剩余 {{ d.remaining_stock }} / {{ d.total_stock }} 份</div>
                <div v-if="isReserveOn(d)" class="dish-reserve">
                  <div class="dish-reserve-info">
                    <span>预约名额 <b>{{ reserveLeft(d) }}</b> / {{ d.reserve_limit }} 份</span>
                    <small v-if="d.pickup_start">取餐 {{ d.pickup_start }}-{{ d.pickup_end }} · 截止 {{ cutoffShort(d.reserve_cutoff) }}</small>
                  </div>
                  <button type="button" class="reserve-btn" :disabled="!canReserve(d)" @click="openReserve(d)">
                    {{ reserveBtnText(d) }}
                  </button>
                </div>
              </div>
            </article>
          </div>
        </div>
      </section>

      <aside class="ct-side">
        <div class="card ct-cart">
          <div class="between">
            <h3 class="ct-section-title" style="margin:0">我的餐盘</h3>
            <span class="ct-count">{{ cartCount }} 份</span>
          </div>

          <div v-if="!cartItems.length" class="ct-cart-empty">
            <span>餐</span>
            <p>还没有选菜，从左侧菜单挑几道吧</p>
          </div>
          <div v-else class="ct-cart-list">
            <div v-for="it in cartItems" :key="it.menuId" class="ct-cart-row">
              <div class="ct-cart-info">
                <strong>{{ it.name }}</strong>
                <small>¥{{ money(it.price) }} × {{ it.quantity }}</small>
              </div>
              <div class="dish-op">
                <button type="button" class="step-btn" @click="changeQty(it, -1)">－</button>
                <b class="step-num">{{ it.quantity }}</b>
                <button type="button" class="step-btn" :disabled="it.quantity >= it.remaining_stock" @click="changeQty(it, 1)">＋</button>
              </div>
            </div>
          </div>

          <div class="ct-form">
            <div class="field">
              <label>为谁订餐</label>
              <select class="input" v-model.number="form.elderlyId">
                <option v-if="!menu.linkedElderly.length" :value="0">我自己（{{ menu.me.name }}）</option>
                <option v-for="e in menu.linkedElderly" :key="e.id" :value="e.id">
                  {{ e.relation }} · {{ e.name }}
                </option>
                <option v-if="menu.linkedElderly.length" :value="0">其他 · 仅本人（{{ menu.me.name }}）</option>
              </select>
            </div>

            <div class="field">
              <label>用餐方式</label>
              <div class="ct-toggle">
                <button type="button" :class="{ on: form.orderType === 'DINE_IN' }" @click="form.orderType = 'DINE_IN'">到店就餐</button>
                <button type="button" :class="{ on: form.orderType === 'DELIVERY' }" @click="form.orderType = 'DELIVERY'">送餐上门</button>
              </div>
            </div>

            <div class="field">
              <label>{{ form.orderType === 'DELIVERY' ? '送餐时段' : '到店就餐时段' }}</label>
              <div class="ct-slots">
                <button v-for="s in slots" :key="s" type="button" class="ct-slot" :class="{ on: form.slotTime === s }"
                        @click="form.slotTime = s">{{ s }}</button>
              </div>
            </div>

            <div v-if="form.orderType === 'DELIVERY'" class="field">
              <label>送餐地址</label>
              <input class="input" v-model="form.deliveryAddress" placeholder="楼栋、单元、门牌号" />
            </div>

            <div class="ct-form-row">
              <div class="field">
                <label>联系人</label>
                <input class="input" v-model="form.contactName" />
              </div>
              <div class="field">
                <label>联系电话</label>
                <input class="input" v-model="form.contactPhone" />
              </div>
            </div>

            <div class="field">
              <label>备注（可选）</label>
              <input class="input" v-model="form.remark" placeholder="如：少盐、米饭软一点" />
            </div>
          </div>

          <div class="ct-total">
            <span>合计</span>
            <strong>¥{{ money(total) }}</strong>
          </div>
          <button class="btn wide ct-submit" :disabled="submitting || !cartItems.length" @click="submitOrder">
            {{ submitting ? '提交中…' : (form.orderType === 'DELIVERY' ? '提交送餐订单' : '提交到店订单') }}
          </button>
          <p class="ct-hint">提交后可在下方订单中「模拟支付」；餐食做好后由管理端推进状态。</p>
        </div>
      </aside>
    </div>

    <section class="card ct-orders ct-reserves" ref="reserves">
      <div class="between">
        <div>
          <span class="ct-section-kicker">预约自取</span>
          <h3 class="ct-section-title" style="margin:2px 0 0">我的预约</h3>
        </div>
        <button type="button" class="btn plain ct-refresh" @click="loadReservations">刷新预约</button>
      </div>

      <div v-if="!reservations.length" class="ct-empty" style="margin-top:16px">
        还没有预约记录；带“可预约”标记的菜品可以提前锁定名额，先到先得。
      </div>
      <div v-else class="ct-reserve-list">
        <article v-for="r in reservations" :key="r.id" class="ct-reserve-card" :class="'st-' + r.status">
          <div class="ct-order-head">
            <div>
              <strong class="ct-order-no">{{ r.reservation_no }}</strong>
              <span class="ct-order-meta">{{ r.menu_date }} · {{ r.meal_type }} · 预约于 {{ r.created_at }}</span>
            </div>
            <div class="ct-order-tags">
              <span class="tag" :class="reserveTag(r.status)">{{ r.status }}</span>
            </div>
          </div>

          <div class="ct-reserve-main">
            <div class="ct-reserve-dish">
              <strong>{{ r.dish_name }} × {{ r.qty }}</strong>
              <small>取餐人：{{ r.eater_name || '本人' }} · 合计 ¥{{ money(r.amount) }}（到店支付）</small>
            </div>
            <div class="ct-reserve-time">
              <span>取餐时段</span>
              <b>{{ r.pickup_start || '—' }} - {{ r.pickup_end || '—' }}</b>
            </div>
          </div>

          <div v-if="r.status === '已预约'" class="ct-code-box">
            <span class="ct-code-label">取餐码</span>
            <strong class="ct-code">{{ r.verify_code }}</strong>
            <small>请在取餐时段到社区食堂出示取餐码；取餐时段开始前可取消预约，超过时段未核销将记为爽约。</small>
          </div>
          <div v-else-if="r.status === '已爽约'" class="ct-reserve-note err">
            超过取餐时段未核销，已记录爽约{{ r.no_show_at ? '（' + r.no_show_at + '）' : '' }}。
          </div>
          <div v-else-if="r.status === '已核销'" class="ct-reserve-note ok">
            已核销取餐{{ r.picked_at ? '（' + r.picked_at + '）' : '' }}。
          </div>
          <div v-else-if="r.status === '已取消'" class="ct-reserve-note muted">
            预约已取消{{ r.cancelled_at ? '（' + r.cancelled_at + '）' : '' }}，名额与库存已退回。
          </div>

          <div v-if="r.status === '已预约'" class="ct-order-foot">
            <span class="ct-order-total">取餐码仅限本人取餐使用</span>
            <div class="ct-order-actions">
              <button v-if="canCancelReserve(r)" type="button" class="btn plain ct-small-btn" @click="cancelReserve(r)">取消预约</button>
              <span v-else class="ct-no-cancel">取餐时段已开始，不可取消</span>
            </div>
          </div>
        </article>
      </div>
    </section>

    <section class="card ct-orders" ref="orders">
      <div class="between">
        <div>
          <span class="ct-section-kicker">订餐记录</span>
          <h3 class="ct-section-title" style="margin:2px 0 0">我的订餐</h3>
        </div>
        <button type="button" class="btn plain ct-refresh" @click="loadOrders">刷新订单</button>
      </div>

      <div v-if="!orders.length" class="ct-empty" style="margin-top:16px">还没有订餐记录，先选一份营养餐吧。</div>
      <div v-else class="ct-order-list">
        <article v-for="o in orders" :key="o.id" class="ct-order">
          <div class="ct-order-head">
            <div>
              <strong class="ct-order-no">{{ o.order_no }}</strong>
              <span class="ct-order-meta">{{ o.created_at }} · {{ o.meal_time }} {{ o.slot_time }}</span>
            </div>
            <div class="ct-order-tags">
              <span class="tag" :class="statusTag(o.status)">{{ o.status }}</span>
              <span class="tag" :class="o.pay_status === '已支付' ? 'ok' : 'warn'">
                {{ o.pay_status }}<template v-if="o.pay_status === '未支付'">（模拟）</template>
              </span>
            </div>
          </div>

          <div class="ct-steps">
            <div v-for="(s, i) in stepsOf(o)" :key="s" class="ct-step" :class="{ done: i <= stepIndex(o), now: i === stepIndex(o) }">
              <i></i><span>{{ s }}</span>
            </div>
          </div>

          <div class="ct-order-body">
            <div class="ct-order-items">
              <span v-for="it in o.items" :key="it.id" class="ct-order-item">{{ it.dish_name }} × {{ it.quantity }}</span>
            </div>
            <div class="ct-order-info">
              <span>就餐人：{{ o.eater_name }}</span>
              <span>{{ o.order_type === 'DELIVERY' ? '送餐上门' : '到店就餐' }}<template v-if="o.order_type === 'DELIVERY'"> · {{ o.delivery_address }}</template></span>
              <span v-if="o.remark">备注：{{ o.remark }}</span>
            </div>
          </div>

          <div class="ct-order-foot">
            <span class="ct-order-total">合计 <b>¥{{ money(o.total_amount) }}</b></span>
            <div class="ct-order-actions">
              <button v-if="o.pay_status === '未支付'" type="button" class="btn orange ct-small-btn" @click="pay(o)">模拟支付</button>
              <button v-if="o.status === '已送达'" type="button" class="btn ct-small-btn" @click="openEval(o)">评价订单</button>
              <span v-if="o.status === '已评价'" class="ct-evaluated">★ {{ o.rating }} 分 · {{ o.evaluate }}</span>
            </div>
          </div>

          <div v-if="evalId === o.id" class="ct-eval">
            <div class="ct-stars">
              <span>满意度</span>
              <button v-for="n in 5" :key="n" type="button" class="ct-star" :class="{ on: n <= evalForm.rating }"
                      @click="evalForm.rating = n">★</button>
            </div>
            <input class="input" v-model="evalForm.evaluate" placeholder="说说这顿饭怎么样（口味、配送等）" />
            <div class="row">
              <button type="button" class="btn ct-small-btn" :disabled="evalSaving" @click="submitEval(o)">提交评价</button>
              <button type="button" class="btn plain ct-small-btn" @click="evalId = 0">取消</button>
            </div>
          </div>
        </article>
      </div>
    </section>

    <div v-if="reserveDish" class="ct-modal-mask" @click.self="closeReserve">
      <div class="ct-modal" role="dialog" aria-modal="true" aria-label="预约自取">
        <div class="between">
          <h3 class="ct-section-title" style="margin:0">预约自取 · {{ reserveDish.name }}</h3>
          <button type="button" class="ct-modal-close" aria-label="关闭" @click="closeReserve">×</button>
        </div>
        <p class="ct-modal-desc">{{ reserveDish.description || '当日新鲜制作' }}</p>
        <div class="ct-modal-meta">
          <span>单价 ¥{{ money(reserveDish.price) }}/{{ reserveDish.unit || '份' }}</span>
          <span>取餐 {{ reserveDish.pickup_start }} - {{ reserveDish.pickup_end }}（{{ reserveDish.menu_date }}）</span>
          <span>预约截止 {{ reserveDish.reserve_cutoff || '—' }}</span>
          <span>剩余名额 {{ reserveLeft(reserveDish) }} 份</span>
        </div>
        <div class="field">
          <label>预约份数</label>
          <div class="dish-op">
            <button type="button" class="step-btn" @click="stepReserveQty(-1)">－</button>
            <b class="step-num">{{ reserveForm.quantity }}</b>
            <button type="button" class="step-btn" :disabled="reserveForm.quantity >= reserveMax" @click="stepReserveQty(1)">＋</button>
            <span class="muted">最多 {{ reserveMax }} 份</span>
          </div>
        </div>
        <div class="field">
          <label>为谁预约（取餐人）</label>
          <select class="input" v-model.number="reserveForm.elderlyId">
            <option v-if="!menu.linkedElderly.length" :value="0">我自己（{{ menu.me.name }}）</option>
            <option v-for="e in menu.linkedElderly" :key="e.id" :value="e.id">{{ e.relation }} · {{ e.name }}</option>
            <option v-if="menu.linkedElderly.length" :value="0">其他 · 仅本人（{{ menu.me.name }}）</option>
          </select>
        </div>
        <div class="ct-total">
          <span>合计</span>
          <strong>¥{{ money(reserveAmount) }}</strong>
        </div>
        <p class="ct-hint">
          预约成功后生成 6 位取餐码；请在取餐时段内到社区食堂出示取餐码核销，餐费到店支付。
          取餐时段开始前可取消预约；超过取餐时段未核销将记为爽约。
        </p>
        <div class="ct-modal-actions">
          <button type="button" class="btn plain" @click="closeReserve">再想想</button>
          <button type="button" class="btn" :disabled="reserveSubmitting || !reserveForm.quantity" @click="submitReserve">
            {{ reserveSubmitting ? '预约中…' : '确认预约' }}
          </button>
        </div>
      </div>
    </div>
  </div>
</template>

<script>
import api from '../api';

export default {
  data() {
    return {
      loading: true,
      mealTypes: ['午餐', '晚餐'],
      activeMeal: '午餐',
      activeCategory: 0,
      menu: { date: '', categories: [], dishes: [], linkedElderly: [], me: { name: '', phone: '' } },
      cart: {},
      orders: [],
      reservations: [],
      reserveDish: null,
      reserveForm: { elderlyId: 0, quantity: 1 },
      reserveSubmitting: false,
      submitting: false,
      toast: { text: '', type: '' },
      form: {
        elderlyId: 0,
        orderType: 'DINE_IN',
        slotTime: '',
        deliveryAddress: '',
        contactName: '',
        contactPhone: '',
        remark: ''
      },
      evalId: 0,
      evalSaving: false,
      evalForm: { rating: 5, evaluate: '' }
    };
  },
  computed: {
    visibleDishes() {
      return (this.menu.dishes || []).filter(d =>
        d.meal_type === this.activeMeal && (this.activeCategory === 0 || Number(d.category_id) === Number(this.activeCategory)));
    },
    cartItems() {
      const map = {};
      (this.menu.dishes || []).forEach(d => { map[d.id] = d; });
      return Object.keys(this.cart)
        .map(id => {
          const d = map[id];
          if (!d) { return null; }
          return { ...d, menuId: d.id, quantity: this.cart[id] };
        })
        .filter(Boolean);
    },
    cartCount() {
      return this.cartItems.reduce((s, it) => s + it.quantity, 0);
    },
    total() {
      return this.cartItems.reduce((s, it) => s + Number(it.price) * it.quantity, 0);
    },
    slots() {
      return this.activeMeal === '午餐'
        ? ['11:00-11:30', '11:30-12:00', '12:00-12:30']
        : ['17:00-17:30', '17:30-18:00', '18:00-18:30'];
    },
    reserveMax() {
      if (!this.reserveDish) { return 1; }
      const stock = Number(this.reserveDish.remaining_stock || 0);
      const left = this.reserveLeft(this.reserveDish);
      return Math.max(1, Math.min(stock, left, 20));
    },
    reserveAmount() {
      if (!this.reserveDish) { return 0; }
      return Number(this.reserveDish.price || 0) * Number(this.reserveForm.quantity || 0);
    }
  },
  async mounted() {
    await this.loadMenu();
    await Promise.all([this.loadOrders(), this.loadReservations()]);
  },
  methods: {
    money(v) {
      return Number(v || 0).toFixed(2);
    },
    tagList(tags) {
      return String(tags || '').split(/[,，]/).map(s => s.trim()).filter(Boolean);
    },
    qtyOf(menuId) {
      return this.cart[menuId] || 0;
    },
    showToast(text, type, duration) {
      this.toast = { text, type: type || 'ok' };
      clearTimeout(this._toastTimer);
      this._toastTimer = setTimeout(() => { this.toast = { text: '', type: '' }; }, duration || 2800);
    },
    async loadMenu() {
      this.loading = true;
      try {
        const res = await api.get('/canteen/menu');
        const d = res.data || {};
        this.menu = {
          date: d.date || '',
          categories: d.categories || [],
          dishes: d.dishes || [],
          linkedElderly: d.linkedElderly || [],
          me: d.me || { name: '', phone: '' }
        };
        const saved = this.cart;
        const valid = {};
        Object.keys(saved).forEach(k => {
          const dish = this.menu.dishes.find(x => String(x.id) === String(k));
          if (dish) { valid[dish.id] = Math.min(saved[k], dish.remaining_stock); }
        });
        this.cart = valid;
        if (!this.form.contactName) { this.form.contactName = this.menu.me.name; }
        if (!this.form.contactPhone) { this.form.contactPhone = this.menu.me.phone; }
        if (this.menu.linkedElderly.length && !this._defaulted) {
          this._defaulted = true;
          this.form.elderlyId = this.menu.linkedElderly[0].id;
          const e = this.menu.linkedElderly[0];
          if (e.address && !this.form.deliveryAddress) { this.form.deliveryAddress = e.address; }
        }
      } catch (e) {
        this.showToast(e.message, 'err');
      } finally {
        this.loading = false;
      }
    },
    async loadOrders() {
      try {
        const res = await api.get('/canteen/orders');
        this.orders = (res.data && res.data.list) || [];
      } catch (e) {
        this.showToast(e.message, 'err');
      }
    },
    async loadReservations() {
      try {
        const res = await api.get('/canteen/reservations');
        this.reservations = (res.data && res.data.list) || [];
      } catch (e) {
        this.showToast(e.message, 'err');
      }
    },
    isReserveOn(d) {
      if (!d) { return false; }
      return d.reserve_enabled === true || Number(d.reserve_enabled) === 1 || d.reserve_enabled === '1';
    },
    reserveLeft(d) {
      if (!d) { return 0; }
      return Math.max(0, Number(d.reserve_limit || 0) - Number(d.reserve_taken || 0));
    },
    cutoffShort(v) {
      if (!v) { return '—'; }
      const s = String(v);
      return s.length >= 16 ? s.slice(5, 16) : s;
    },
    parseLocal(s) {
      if (!s) { return null; }
      const t = Date.parse(String(s).replace(/-/g, '/'));
      return isNaN(t) ? null : new Date(t);
    },
    reserveState(d) {
      if (!this.isReserveOn(d)) { return 'off'; }
      if (Number(d.remaining_stock || 0) <= 0) { return 'soldout'; }
      const now = new Date();
      const cutoff = this.parseLocal(d.reserve_cutoff);
      if (cutoff && now >= cutoff) { return 'cutoff'; }
      const end = this.parseLocal((d.menu_date || '') + ' ' + (d.pickup_end || ''));
      if (end && now >= end) { return 'ended'; }
      if (this.reserveLeft(d) <= 0) { return 'full'; }
      return 'ok';
    },
    canReserve(d) {
      return this.reserveState(d) === 'ok';
    },
    reserveBtnText(d) {
      const st = this.reserveState(d);
      if (st === 'soldout') { return '已售罄'; }
      if (st === 'cutoff') { return '预约已截止'; }
      if (st === 'ended') { return '取餐已结束'; }
      if (st === 'full') { return '已约满'; }
      if (st === 'ok') { return '预约自取'; }
      return '不可预约';
    },
    openReserve(d) {
      if (!this.canReserve(d)) {
        this.showToast(this.reserveBtnText(d), 'err');
        return;
      }
      const linked = this.menu.linkedElderly || [];
      const defaultElder = Number(this.form.elderlyId) || (linked.length ? Number(linked[0].id) : 0);
      this.reserveDish = d;
      this.reserveForm = { elderlyId: defaultElder, quantity: 1 };
    },
    closeReserve() {
      if (this.reserveSubmitting) { return; }
      this.reserveDish = null;
    },
    stepReserveQty(delta) {
      const next = Math.max(1, Math.min(this.reserveMax, Number(this.reserveForm.quantity || 1) + delta));
      this.reserveForm.quantity = next;
    },
    async submitReserve() {
      if (this.reserveSubmitting || !this.reserveDish) { return; }
      if (!this.canReserve(this.reserveDish)) {
        this.showToast(this.reserveBtnText(this.reserveDish), 'err');
        await this.loadMenu();
        return;
      }
      this.reserveSubmitting = true;
      try {
        const res = await api.post('/canteen/reserve', {
          menuId: this.reserveDish.id,
          quantity: this.reserveForm.quantity,
          elderlyId: this.reserveForm.elderlyId
        });
        const code = res.data && res.data.verifyCode ? res.data.verifyCode : '';
        this.reserveDish = null;
        this.showToast('预约成功！取餐码 ' + code + '，请在取餐时段到社区食堂取餐', 'ok', 6000);
        await Promise.all([this.loadMenu(), this.loadReservations()]);
        const el = this.$refs.reserves;
        if (el && el.scrollIntoView) { el.scrollIntoView({ behavior: 'smooth', block: 'start' }); }
      } catch (e) {
        this.showToast(e.message, 'err', 4000);
        this.reserveDish = null;
        await Promise.all([this.loadMenu(), this.loadReservations()]);
      } finally {
        this.reserveSubmitting = false;
      }
    },
    reserveTag(s) {
      if (s === '已核销') { return 'ok'; }
      if (s === '已爽约') { return 'danger'; }
      if (s === '已预约') { return 'info'; }
      return '';
    },
    canCancelReserve(r) {
      if (!r || r.status !== '已预约') { return false; }
      const start = this.parseLocal((r.menu_date || '') + ' ' + (r.pickup_start || ''));
      if (!start) { return true; }
      return new Date() < start;
    },
    async cancelReserve(r) {
      if (!this.canCancelReserve(r)) { return; }
      if (!window.confirm('确定取消「' + r.dish_name + ' × ' + r.qty + '」的预约吗？取消后名额会释放。')) { return; }
      try {
        const res = await api.post('/canteen/action', { action: 'cancelReserve', id: r.id });
        this.showToast(res.msg || '预约已取消');
      } catch (e) {
        this.showToast(e.message, 'err');
      }
      await Promise.all([this.loadMenu(), this.loadReservations()]);
    },
    switchMeal(m) {
      if (this.activeMeal === m) { return; }
      this.activeMeal = m;
      this.activeCategory = 0;
      this.cart = {};
      this.form.slotTime = this.slots[0];
    },
    changeQty(dish, delta) {
      const id = dish.id;
      const max = Number(dish.remaining_stock || 0);
      const next = Math.max(0, Math.min(max, (this.cart[id] || 0) + delta));
      const nextCart = { ...this.cart };
      if (next <= 0) { delete nextCart[id]; } else { nextCart[id] = next; }
      this.cart = nextCart;
      if (!this.form.slotTime) { this.form.slotTime = this.slots[0]; }
    },
    async submitOrder() {
      if (this.submitting) { return; }
      if (!this.cartItems.length) { this.showToast('请先选择菜品', 'err'); return; }
      if (!this.form.slotTime) { this.form.slotTime = this.slots[0]; }
      if (this.form.orderType === 'DELIVERY' && !(this.form.deliveryAddress || '').trim()) {
        this.showToast('送餐上门请填写送餐地址', 'err');
        return;
      }
      this.submitting = true;
      try {
        const items = this.cartItems.map(it => ({ menuId: it.menuId, quantity: it.quantity }));
        const res = await api.post('/canteen/order', {
          items,
          orderType: this.form.orderType,
          mealTime: this.activeMeal,
          slotTime: this.form.slotTime,
          deliveryAddress: this.form.deliveryAddress,
          contactName: this.form.contactName,
          contactPhone: this.form.contactPhone,
          remark: this.form.remark,
          elderlyId: this.form.elderlyId
        });
        this.showToast('下单成功！订单号 ' + (res.data && res.data.orderNo ? res.data.orderNo : '') + '，请完成模拟支付');
        this.cart = {};
        this.form.remark = '';
        await Promise.all([this.loadMenu(), this.loadOrders()]);
        const el = this.$refs.orders;
        if (el && el.scrollIntoView) { el.scrollIntoView({ behavior: 'smooth', block: 'start' }); }
      } catch (e) {
        this.showToast(e.message, 'err');
        await this.loadMenu();
      } finally {
        this.submitting = false;
      }
    },
    async pay(o) {
      try {
        const res = await api.post('/canteen/action', { action: 'pay', id: o.id });
        this.showToast(res.msg || '支付成功');
        await this.loadOrders();
      } catch (e) {
        this.showToast(e.message, 'err');
      }
    },
    stepsOf(o) {
      return o.order_type === 'DELIVERY'
        ? ['已下单', '备餐中', '配送中', '已送达', '已评价']
        : ['已下单', '备餐中', '已送达', '已评价'];
    },
    stepIndex(o) {
      const steps = this.stepsOf(o);
      const idx = steps.indexOf(o.status);
      return idx < 0 ? 0 : idx;
    },
    statusTag(s) {
      if (s === '已评价') { return 'ok'; }
      if (s === '已送达') { return 'info'; }
      if (s === '配送中' || s === '备餐中') { return 'warn'; }
      return '';
    },
    openEval(o) {
      this.evalId = o.id;
      this.evalForm = { rating: 5, evaluate: '' };
    },
    async submitEval(o) {
      if (this.evalSaving) { return; }
      this.evalSaving = true;
      try {
        const res = await api.post('/canteen/action', {
          action: 'evaluate', id: o.id, rating: this.evalForm.rating, evaluate: this.evalForm.evaluate
        });
        this.showToast(res.msg || '评价成功');
        this.evalId = 0;
        await this.loadOrders();
      } catch (e) {
        this.showToast(e.message, 'err');
      } finally {
        this.evalSaving = false;
      }
    }
  }
};
</script>

<style scoped>
.canteen-page { position: relative; }
.ct-hero {
  display: flex; justify-content: space-between; gap: 24px; flex-wrap: wrap;
  padding: 28px 32px; margin-bottom: 22px; border-radius: 24px; color: #fff;
  background: linear-gradient(125deg, #1f6b57, #3a9577 58%, #d98b4a);
  box-shadow: 0 16px 36px rgba(31, 107, 87, .2);
}
.ct-kicker { font-size: 12px; font-weight: 750; letter-spacing: 2px; color: rgba(255, 255, 255, .8); }
.ct-hero h2 { margin: 8px 0 8px; font-size: 30px; line-height: 1.35; }
.ct-hero p { margin: 0; max-width: 620px; color: rgba(255, 255, 255, .88); font-size: 15px; line-height: 1.7; }
.ct-hero-side { display: flex; flex-direction: column; justify-content: center; gap: 10px; align-items: flex-end; }
.ct-date { padding: 6px 13px; border-radius: 999px; background: rgba(255, 255, 255, .16); border: 1px solid rgba(255, 255, 255, .24); font-size: 13px; font-weight: 650; }
.ct-subsidy { max-width: 330px; padding: 11px 14px; border-radius: 14px; background: rgba(255, 250, 240, .94); color: #7a531f; font-size: 13px; line-height: 1.6; }
.ct-subsidy b { color: #b0641f; }

.ct-toast { position: fixed; top: 92px; left: 50%; transform: translateX(-50%); z-index: 80; padding: 12px 22px; border-radius: 12px; background: #e6f5ed; color: #1f6b4f; font-weight: 650; box-shadow: 0 10px 28px rgba(24, 70, 55, .16); }
.ct-toast.err { background: #fde9e7; color: #a83d38; }

.ct-grid { display: grid; grid-template-columns: minmax(0, 1.65fr) minmax(0, 1fr); gap: 20px; align-items: start; }
.ct-menu .card { margin-bottom: 0; }
.ct-menu-head { margin-bottom: 14px; }
.ct-section-kicker { display: block; font-size: 12px; font-weight: 750; letter-spacing: 2px; color: #398372; margin-bottom: 4px; }
.ct-section-title { margin: 0; font-size: 21px; color: #21382f; }
.ct-meal-tabs { display: inline-flex; padding: 4px; border-radius: 12px; background: #eef4f1; }
.ct-meal-tab { padding: 8px 18px; border: 0; border-radius: 9px; background: transparent; color: #63766d; font-weight: 700; cursor: pointer; }
.ct-meal-tab.on { background: #fff; color: #1f6b57; box-shadow: 0 3px 10px rgba(30, 80, 64, .12); }
.ct-cats { display: flex; flex-wrap: wrap; gap: 8px; margin-bottom: 16px; }
.ct-cat { padding: 7px 14px; border-radius: 999px; border: 1px solid #dbe8e2; background: #fff; color: #557066; font-size: 13px; cursor: pointer; transition: all .16s; }
.ct-cat:hover { border-color: #9fd0be; color: #1f6b57; }
.ct-cat.on { background: #1f6b57; border-color: #1f6b57; color: #fff; font-weight: 650; }
.ct-empty { padding: 34px 0 16px; text-align: center; color: #93a59c; font-size: 14px; }
.ct-dish-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 14px; }
.dish-card { position: relative; overflow: hidden; padding: 0; border: 1px solid #e3ede8; border-radius: 16px; background: #fbfdfc; transition: box-shadow .18s, transform .18s, border-color .18s; }
.dish-card:hover { transform: translateY(-2px); border-color: #b9ddcf; box-shadow: 0 10px 24px rgba(30, 80, 64, .08); }
.dish-card.soldout { opacity: .66; }
.dish-cover { position: relative; height: 138px; background: linear-gradient(135deg, #fff2e2, #f6e6d3); display: grid; place-items: center; overflow: hidden; }
.dish-cover img { width: 100%; height: 100%; object-fit: cover; display: block; }
.dish-cover .dish-icon { width: 54px; height: 54px; font-size: 24px; }
.dish-cat-badge { position: absolute; left: 10px; top: 10px; padding: 3px 9px; border-radius: 999px; background: rgba(255, 255, 255, .92); color: #2f6f5c; font-size: 11.5px; font-weight: 650; box-shadow: 0 2px 8px rgba(25, 60, 45, .12); }
.dish-soldout { position: absolute; right: 10px; top: 10px; padding: 3px 9px; border-radius: 999px; background: rgba(60, 66, 63, .82); color: #fff; font-size: 11.5px; font-weight: 650; }
.dish-content { padding: 14px 16px 13px; }
.dish-top { display: flex; align-items: flex-start; gap: 11px; }
.dish-icon { flex: 0 0 auto; width: 46px; height: 46px; display: grid; place-items: center; border-radius: 14px; background: #fff2e2; color: #c8783d; font-size: 21px; font-weight: 800; }
.dish-title { min-width: 0; flex: 1; }
.dish-title strong { display: block; font-size: 16px; color: #23382f; line-height: 1.4; }
.dish-cat { display: block; margin-top: 2px; font-size: 12px; color: #8a9a92; }
.dish-price { flex: 0 0 auto; color: #c2672c; font-weight: 800; font-size: 18px; }
.dish-price small { font-size: 11px; font-weight: 500; color: #a98d76; }
.dish-desc { margin: 10px 0 8px; min-height: 38px; font-size: 13px; line-height: 1.55; color: #71817a; }
.dish-foot { display: flex; align-items: center; justify-content: space-between; gap: 8px; }
.dish-tags { display: flex; flex-wrap: wrap; gap: 5px; }
.dish-tag { padding: 2px 7px; border-radius: 6px; background: #eaf5ef; color: #2c7a60; font-size: 11px; }
.dish-op { display: flex; align-items: center; gap: 8px; }
.step-btn { width: 30px; height: 30px; border: 1px solid #cfe1d9; border-radius: 9px; background: #fff; color: #217667; font-weight: 800; cursor: pointer; line-height: 1; }
.step-btn:disabled { opacity: .4; cursor: not-allowed; }
.step-num { min-width: 18px; text-align: center; color: #21382f; }
.add-btn { padding: 7px 12px; border: 0; border-radius: 9px; background: #217667; color: #fff; font-size: 13px; font-weight: 700; cursor: pointer; }
.add-btn:disabled { background: #c2cfc9; cursor: not-allowed; }
.dish-stock { margin-top: 8px; font-size: 11.5px; color: #93a39b; text-align: right; }

.ct-side .card { position: sticky; top: 16px; margin-bottom: 0; }
.ct-cart { padding: 22px; border-radius: 20px; border: 1px solid #e2ede7; box-shadow: 0 10px 28px rgba(28, 72, 58, .07); }
.ct-count { padding: 3px 10px; border-radius: 999px; background: #eef6f2; color: #23705c; font-size: 12px; font-weight: 700; }
.ct-cart-empty { margin: 16px 0 4px; padding: 20px 12px; border: 1px dashed #d8e5df; border-radius: 14px; text-align: center; color: #93a39b; font-size: 13px; }
.ct-cart-empty span { display: inline-grid; place-items: center; width: 38px; height: 38px; margin-bottom: 6px; border-radius: 12px; background: #fff2e2; color: #c8783d; font-weight: 800; }
.ct-cart-empty p { margin: 0; }
.ct-cart-list { margin: 14px 0 6px; }
.ct-cart-row { display: flex; align-items: center; justify-content: space-between; gap: 10px; padding: 10px 0; border-bottom: 1px solid #eef3f0; }
.ct-cart-info strong { display: block; font-size: 14px; color: #2b463c; }
.ct-cart-info small { color: #8a9a92; font-size: 12px; }
.ct-form { margin-top: 14px; }
.ct-form .field { margin-bottom: 13px; }
.ct-form .field label { font-size: 13px; margin-bottom: 5px; color: #4e635a; }
.ct-form .input { min-height: 42px; font-size: 14px; border-radius: 10px; }
.ct-toggle { display: grid; grid-template-columns: 1fr 1fr; gap: 8px; }
.ct-toggle button { min-height: 42px; border: 1px solid #d7e4de; border-radius: 10px; background: #fff; color: #557066; font-weight: 650; cursor: pointer; }
.ct-toggle button.on { background: #e8f4ef; border-color: #2f8a72; color: #1f6b57; }
.ct-slots { display: flex; flex-wrap: wrap; gap: 6px; }
.ct-slot { padding: 7px 10px; border: 1px solid #d7e4de; border-radius: 9px; background: #fff; color: #557066; font-size: 12.5px; cursor: pointer; }
.ct-slot.on { background: #217667; border-color: #217667; color: #fff; font-weight: 650; }
.ct-form-row { display: grid; grid-template-columns: 1fr 1fr; gap: 10px; }
.ct-total { display: flex; align-items: center; justify-content: space-between; margin: 14px 0 10px; padding-top: 13px; border-top: 1px dashed #dce8e2; }
.ct-total span { color: #66786f; font-size: 14px; }
.ct-total strong { color: #c2672c; font-size: 25px; }
.ct-submit { min-height: 48px; border-radius: 12px; font-weight: 750; }
.ct-hint { margin: 9px 0 0; font-size: 12px; line-height: 1.6; color: #95a69d; }

.ct-orders { margin-top: 22px; }
.ct-refresh { min-height: 38px; padding: 0 15px; font-size: 13px; }
.ct-order-list { margin-top: 14px; }
.ct-order { padding: 16px 18px; margin-top: 12px; border: 1px solid #e4ede9; border-radius: 16px; background: #fbfdfc; }
.ct-order-head { display: flex; justify-content: space-between; align-items: flex-start; gap: 12px; flex-wrap: wrap; }
.ct-order-no { display: block; font-size: 15px; color: #23382f; }
.ct-order-meta { display: block; margin-top: 3px; font-size: 12.5px; color: #8a9a92; }
.ct-order-tags { display: flex; gap: 6px; flex-wrap: wrap; }
.ct-steps { display: flex; flex-wrap: wrap; gap: 4px 0; margin: 14px 0 10px; }
.ct-step { display: flex; align-items: center; gap: 6px; margin-right: 18px; color: #aab8b1; font-size: 12.5px; }
.ct-step i { width: 9px; height: 9px; border-radius: 50%; background: #dbe5e0; }
.ct-step.done { color: #2f7a60; }
.ct-step.done i { background: #4ca88a; }
.ct-step.now { font-weight: 750; color: #1f6b57; }
.ct-step.now i { box-shadow: 0 0 0 4px rgba(76, 168, 138, .18); }
.ct-order-body { display: flex; justify-content: space-between; gap: 16px; flex-wrap: wrap; padding: 10px 12px; border-radius: 11px; background: #f2f7f4; }
.ct-order-items { display: flex; flex-wrap: wrap; gap: 7px; }
.ct-order-item { padding: 3px 9px; border-radius: 7px; background: #fff; color: #3f5a4f; font-size: 12.5px; }
.ct-order-info { display: flex; flex-wrap: wrap; gap: 4px 14px; font-size: 12.5px; color: #74857d; }
.ct-order-foot { display: flex; justify-content: space-between; align-items: center; gap: 10px; flex-wrap: wrap; margin-top: 12px; }
.ct-order-total { font-size: 13px; color: #6c7d75; }
.ct-order-total b { color: #c2672c; font-size: 18px; }
.ct-order-actions { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.ct-small-btn { min-height: 36px; padding: 0 14px; font-size: 13px; border-radius: 9px; }
.ct-evaluated { color: #b7791f; font-size: 13px; }
.ct-eval { margin-top: 12px; padding: 12px; border-radius: 12px; background: #fff8ec; border: 1px solid #f2e3c4; }
.ct-stars { display: flex; align-items: center; gap: 4px; margin-bottom: 8px; font-size: 13px; color: #7c6637; }
.ct-star { border: 0; background: transparent; color: #e2d3b4; font-size: 22px; cursor: pointer; line-height: 1; }
.ct-star.on { color: #e0a23a; }
.ct-eval .input { min-height: 42px; font-size: 14px; margin-bottom: 8px; }

.dish-reserve-badge {
  position: absolute; right: 10px; top: 10px; padding: 3px 9px; border-radius: 999px;
  background: rgba(31, 107, 87, .92); color: #fff; font-size: 11.5px; font-weight: 700;
  box-shadow: 0 2px 8px rgba(25, 60, 45, .16);
}
.dish-reserve {
  display: flex; align-items: center; justify-content: space-between; gap: 8px; flex-wrap: wrap;
  margin-top: 10px; padding: 9px 11px; border-radius: 11px; background: #f1f8f4; border: 1px solid #d9ebe2;
}
.dish-reserve-info { min-width: 0; }
.dish-reserve-info span { display: block; font-size: 12.5px; color: #355647; }
.dish-reserve-info b { color: #1f6b57; font-size: 15px; }
.dish-reserve-info small { display: block; margin-top: 2px; font-size: 11.5px; color: #7f9489; line-height: 1.45; }
.reserve-btn {
  flex: 0 0 auto; padding: 7px 12px; border: 0; border-radius: 9px;
  background: #1f6b57; color: #fff; font-size: 12.5px; font-weight: 700; cursor: pointer;
}
.reserve-btn:disabled { background: #c2cfc9; cursor: not-allowed; }

.ct-reserve-list { margin-top: 14px; }
.ct-reserve-card { padding: 16px 18px; margin-top: 12px; border: 1px solid #e4ede9; border-left: 4px solid #9fc6b7; border-radius: 16px; background: #fbfdfc; }
.ct-reserve-card.st-已预约 { border-left-color: #3f86c6; }
.ct-reserve-card.st-已核销 { border-left-color: #3f9a75; }
.ct-reserve-card.st-已爽约 { border-left-color: #c4554d; }
.ct-reserve-card.st-已取消 { border-left-color: #c2cfc9; opacity: .88; }
.ct-reserve-main { display: flex; justify-content: space-between; align-items: center; gap: 14px; flex-wrap: wrap; margin-top: 12px; }
.ct-reserve-dish strong { display: block; font-size: 16px; color: #23382f; }
.ct-reserve-dish small { display: block; margin-top: 3px; font-size: 12.5px; color: #7a8c83; }
.ct-reserve-time { text-align: right; font-size: 12px; color: #82958c; }
.ct-reserve-time b { display: block; margin-top: 2px; font-size: 15px; color: #1f6b57; }
.ct-code-box {
  display: flex; align-items: center; gap: 14px; flex-wrap: wrap;
  margin-top: 12px; padding: 12px 14px; border-radius: 12px; background: #eef7f2; border: 1px dashed #a9d2c0;
}
.ct-code-label { font-size: 13px; font-weight: 700; color: #2f6f5c; }
.ct-code { font-size: 28px; letter-spacing: 5px; color: #1f6b57; font-family: ui-monospace, Consolas, monospace; }
.ct-code-box small { flex: 1; min-width: 180px; font-size: 12px; line-height: 1.55; color: #6d8277; }
.ct-reserve-note { margin-top: 12px; padding: 10px 12px; border-radius: 10px; font-size: 13px; line-height: 1.55; }
.ct-reserve-note.ok { background: #e9f6ef; color: #23694f; }
.ct-reserve-note.err { background: #fdeceb; color: #a4403b; }
.ct-reserve-note.muted { background: #f3f6f5; color: #73847c; }
.ct-no-cancel { font-size: 12.5px; color: #93a49b; }

.ct-modal-mask {
  position: fixed; inset: 0; z-index: 90; display: flex; align-items: center; justify-content: center;
  padding: 18px; background: rgba(20, 42, 35, .42);
}
.ct-modal {
  width: 100%; max-width: 450px; max-height: 88vh; overflow-y: auto;
  padding: 22px; border-radius: 20px; background: #fff; box-shadow: 0 24px 60px rgba(18, 45, 36, .28);
}
.ct-modal-close { border: 0; background: transparent; font-size: 26px; line-height: 1; color: #8a9a92; cursor: pointer; }
.ct-modal-desc { margin: 8px 0 10px; font-size: 13px; line-height: 1.6; color: #71817a; }
.ct-modal-meta { display: flex; flex-wrap: wrap; gap: 6px 14px; padding: 10px 12px; border-radius: 11px; background: #f2f7f4; font-size: 12.5px; color: #4e635a; }
.ct-modal .field { margin: 14px 0 0; }
.ct-modal .field label { display: block; margin-bottom: 6px; font-size: 13px; color: #4e635a; }
.ct-modal .input { width: 100%; min-height: 42px; font-size: 14px; border-radius: 10px; }
.ct-modal .muted { font-size: 12.5px; color: #8a9a92; }
.ct-modal-actions { display: flex; justify-content: flex-end; gap: 10px; margin-top: 14px; }
.ct-modal-actions .btn { min-height: 44px; padding: 0 20px; border-radius: 11px; }

@media (max-width: 980px) {
  .ct-grid { grid-template-columns: 1fr; }
  .ct-side .card { position: static; }
  .ct-hero-side { align-items: flex-start; }
}
@media (max-width: 640px) {
  .ct-dish-grid { grid-template-columns: 1fr; }
  .ct-form-row { grid-template-columns: 1fr; }
}

/* 长辈模式适配 */
:global(.elder-mode) .ct-hero h2 { font-size: 34px; }
:global(.elder-mode) .ct-hero p { font-size: 20px; }
:global(.elder-mode) .dish-title strong { font-size: 22px; }
:global(.elder-mode) .dish-desc { font-size: 18px; }
:global(.elder-mode) .add-btn, :global(.elder-mode) .ct-cat, :global(.elder-mode) .ct-meal-tab,
:global(.elder-mode) .reserve-btn { font-size: 19px; }
:global(.elder-mode) .dish-reserve-info span, :global(.elder-mode) .dish-reserve-info small { font-size: 16px; }
:global(.elder-mode) .ct-reserve-dish strong { font-size: 20px; }
:global(.elder-mode) .ct-code { font-size: 36px; }
</style>
