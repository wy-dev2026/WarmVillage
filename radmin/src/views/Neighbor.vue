<template>
  <div class="page neighbor-admin">
    <div class="dashboard-head">
      <div>
        <span class="page-kicker">邻里互助 · 居民点单 / 社区派单 / 能人接单 / 随手拍公共报修</span>
        <h2>求助审核派单、公共报修受理与社区能人库</h2>
        <p>便民求助：居民、家属或网格员代发，管理员审核后社区能人按技能接单，15 分钟无人接单由管理员兜底派单。公共报修：居民随手拍上传，管理员受理并派给网格员，网格员处理完成回传照片，居民确认评价。</p>
      </div>
      <div class="dashboard-date">便民求助：待审核 → 待接单 → 服务中 → 待确认 → 已完成<br>公共报修：待审核 → 管理员派网格员处理 → 待确认 → 已完成</div>
    </div>

    <div class="grid stats-grid">
      <div v-for="(v, k) in counts" :key="k" class="card stat">
        <div class="stat-icon" style="--stat-color:#b3702a">帮</div>
        <div>
          <span class="stat-label">{{ k }}</span>
          <span class="num">{{ v }}</span>
        </div>
      </div>
    </div>

    <div class="card">
      <el-tabs v-model="tab">
        <el-tab-pane label="求助流转" name="flow">
          <div class="table-toolbar">
            <div class="flex">
              <el-select v-model="statusFilter" placeholder="全部状态" clearable style="width:130px" @change="load">
                <el-option v-for="s in statusList" :key="s" :label="s" :value="s" />
              </el-select>
              <el-input v-model="keyword" placeholder="搜索单号 / 标题 / 求助人 / 能人 / 网格员" clearable style="width:250px" />
            </div>
            <div class="flex">
              <el-button @click="load">刷新</el-button>
              <el-button type="primary" @click="openProxy">代发求助</el-button>
            </div>
          </div>

          <el-table :data="filtered" size="small" stripe v-loading="loading">
            <el-table-column label="单号 / 提交" width="165">
              <template #default="{ row }">
                <span class="mono">{{ row.request_no }}</span>
                <div class="muted">{{ row.created_at }}</div>
              </template>
            </el-table-column>
            <el-table-column label="求助人" width="150">
              <template #default="{ row }">
                <b>{{ row.requester_name }}</b>
                <div class="muted">{{ row.contact_phone || '—' }}</div>
                <el-tag v-if="row.proxy_type && row.proxy_type !== '本人'" size="small" type="warning" effect="plain">
                  {{ row.proxy_type }}
                </el-tag>
                <span v-if="row.proxy_by" class="muted"> {{ row.proxy_by }}</span>
              </template>
            </el-table-column>
            <el-table-column label="类型" width="96">
              <template #default="{ row }">
                <el-tag size="small" :type="row.is_public_repair ? 'warning' : 'info'" effect="plain">{{ row.category }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="求助 / 报修内容" min-width="230">
              <template #default="{ row }">
                <b>{{ row.title }}</b>
                <div class="muted">{{ row.content || '—' }}</div>
                <div class="muted">地点：{{ row.address || '—' }} · 期望：{{ row.preferred_time || '不限' }}</div>
                <div v-if="row.before_photo" class="photo-line">
                  <img class="thumb" :src="photoUrl(row.before_photo)" alt="现场照片" />
                  <span class="muted">现场照片（随手拍）</span>
                </div>
              </template>
            </el-table-column>
            <el-table-column label="状态" width="132">
              <template #default="{ row }">
                <el-tag size="small" :type="statusType(row.status)">{{ row.is_public_repair && row.status === '服务中' ? '处理中 · 网格员' : row.status }}</el-tag>
                <div v-if="row.status === '待接单'" class="countdown" :class="{ danger: overdue(row) }">
                  {{ overdue(row) ? '超时未接 · 待派单' : '接单倒计时 ' + countdown(row) }}
                </div>
                <div v-if="row.status === '已驳回' && row.reject_reason" class="reject-note">
                  原因：{{ row.reject_reason }}
                </div>
              </template>
            </el-table-column>
            <el-table-column label="处理人 / 记录 / 回访" min-width="250">
              <template #default="{ row }">
                <template v-if="row.grid_name">
                  <div>
                    <b>{{ row.grid_name }}</b>
                    <span class="muted"> {{ row.grid_phone || '' }}</span>
                    <el-tag size="small" type="primary" effect="plain" style="margin-left:4px">
                      {{ row.dispatch_type || '管理员派网格员' }}
                    </el-tag>
                  </div>
                  <div class="muted">派单：{{ row.accepted_at || '—' }}</div>
                  <div v-if="row.handle_note" class="record-text">处理说明：{{ row.handle_note }}</div>
                  <div v-if="row.after_photo" class="photo-line">
                    <img class="thumb" :src="photoUrl(row.after_photo)" alt="处理回传照片" />
                    <span class="muted">处理完成回传照片</span>
                  </div>
                  <div v-if="row.handled_at" class="muted">处理完成：{{ row.handled_at }}</div>
                </template>
                <template v-else-if="row.expert_name">
                  <div>
                    <b>{{ row.expert_name }}</b>
                    <span class="muted"> {{ row.expert_phone || '' }}</span>
                    <el-tag size="small" :type="row.dispatch_type === '管理员兜底派单' ? 'warning' : 'success'" effect="plain" style="margin-left:4px">
                      {{ row.dispatch_type || '能人接单' }}
                    </el-tag>
                  </div>
                  <div class="muted">接单：{{ row.accepted_at }}</div>
                  <div v-if="row.service_record" class="record-text">记录：{{ row.service_record }}</div>
                  <div v-if="row.service_summary" class="record-text">小结：{{ row.service_summary }}</div>
                </template>
                <span v-else class="muted">{{ row.is_public_repair ? '待管理员受理派网格员' : '尚未接单 / 派单' }}</span>
                <div v-if="row.evaluate" class="muted">评价：★ {{ row.rating || 5 }} {{ row.evaluate }}</div>
                <div v-if="row.revisit_result" class="revisit-text">
                  回访：{{ row.revisit_result }}<template v-if="row.revisit_note">（{{ row.revisit_note }}）</template>
                  <span class="muted"> · {{ row.revisited_by }}</span>
                </div>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="225" fixed="right">
              <template #default="{ row }">
                <template v-if="isAdmin">
                  <template v-if="row.status === '待审核'">
                    <template v-if="row.is_public_repair">
                      <el-button size="small" type="primary" @click="openGridDispatch(row)">受理派网格员</el-button>
                      <el-button size="small" type="danger" plain @click="openReject(row)">驳回</el-button>
                    </template>
                    <template v-else>
                      <el-button size="small" type="success" @click="approve(row)">通过</el-button>
                      <el-button size="small" type="danger" plain @click="openReject(row)">驳回</el-button>
                    </template>
                  </template>
                  <template v-else-if="row.status === '待接单'">
                    <el-button size="small" type="warning" :disabled="!overdue(row)" @click="openDispatch(row)">兜底派单</el-button>
                    <div v-if="!overdue(row)" class="muted tip-small">15 分钟后可兜底</div>
                  </template>
                  <template v-else-if="row.status === '已完成'">
                    <el-button size="small" type="primary" @click="openRevisit(row)">{{ row.revisit_result ? '修改回访' : '回访' }}</el-button>
                  </template>
                  <span v-else-if="row.status === '服务中' && row.is_public_repair" class="muted">网格员处理中，等待回传照片</span>
                  <span v-else-if="row.status === '待确认' && row.is_public_repair" class="muted">等待居民确认报修结果</span>
                  <span v-else class="muted">{{ statusHint(row.status) }}</span>
                </template>
                <template v-else>
                  <el-button v-if="isMyGridTask(row)" size="small" type="primary" @click="openGridHandle(row)">处理完成回传照片</el-button>
                  <span v-else class="muted">{{ row.is_public_repair ? '仅受理网格员可回传处理结果' : '仅管理员可审核 / 派单 / 回访' }}</span>
                </template>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane v-if="isAdmin" label="社区能人库" name="expert">
          <div class="table-toolbar">
            <span class="muted">社区能人 = 社区里会维修、陪诊、理发等的居民；新增时自动创建登录账号，初始密码 expert123</span>
            <el-button type="primary" @click="openExpert()">新增能人</el-button>
          </div>
          <el-table :data="experts" size="small" stripe v-loading="loading">
            <el-table-column prop="id" label="ID" width="55" />
            <el-table-column label="姓名 / 电话" width="140">
              <template #default="{ row }">
                <b>{{ row.name }}</b>
                <div class="muted">{{ row.phone }}</div>
              </template>
            </el-table-column>
            <el-table-column label="技能" min-width="160">
              <template #default="{ row }">
                <span v-for="s in skillList(row.skills)" :key="s" class="skill-tag">{{ s }}</span>
              </template>
            </el-table-column>
            <el-table-column prop="service_area" label="服务区域" width="100" />
            <el-table-column prop="intro" label="简介" min-width="190" show-overflow-tooltip />
            <el-table-column label="登录账号" width="100">
              <template #default="{ row }"><span class="mono">{{ row.account || '—' }}</span></template>
            </el-table-column>
            <el-table-column label="状态" width="78">
              <template #default="{ row }">
                <el-tag size="small" :type="row.status === '在岗' ? 'success' : 'info'">{{ row.status }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="接单 / 完成 / 评分" width="150">
              <template #default="{ row }">
                {{ row.assigned || 0 }} / {{ row.finished || 0 }} / {{ row.avg_rating || '—' }}
              </template>
            </el-table-column>
            <el-table-column label="操作" width="150" fixed="right">
              <template #default="{ row }">
                <el-button link type="primary" size="small" @click="openExpert(row)">编辑</el-button>
                <el-button link :type="row.status === '在岗' ? 'warning' : 'success'" size="small" @click="toggleExpert(row)">
                  {{ row.status === '在岗' ? '停用' : '启用' }}
                </el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane v-if="isAdmin" label="回访统计" name="stats">
          <div class="metric-grid">
            <div class="metric"><span>求助总数</span><b>{{ summary.total || 0 }}</b></div>
            <div class="metric"><span>已完成</span><b>{{ summary.done || 0 }}</b></div>
            <div class="metric"><span>完成率</span><b>{{ completionRate }}%</b></div>
            <div class="metric"><span>已驳回</span><b>{{ summary.rejected || 0 }}</b></div>
            <div class="metric"><span>兜底派单数</span><b>{{ summary.fallback || 0 }}</b></div>
            <div class="metric"><span>平均评分</span><b>{{ summary.avgRating || '—' }}</b></div>
            <div class="metric"><span>平均接单用时</span><b>{{ dur(summary.avgAcceptSeconds) }}</b></div>
            <div class="metric"><span>平均服务用时</span><b>{{ dur(summary.avgServiceSeconds) }}</b></div>
            <div class="metric"><span>已回访</span><b>{{ summary.revisited || 0 }}</b></div>
          </div>

          <div class="stats-two">
            <div class="sub-card">
              <h4>各类型求助统计</h4>
              <div v-if="!categoryStats.length" class="muted">暂无数据</div>
              <div v-for="c in categoryStats" :key="c.category" class="cat-row">
                <div class="cat-row-head">
                  <span>{{ c.category }}</span>
                  <span class="muted">共 {{ c.total }} 单 · 已完成 {{ c.done || 0 }}</span>
                </div>
                <div class="cat-bar"><i :style="{ width: barWidth(c.total) + '%' }"></i></div>
              </div>
            </div>
            <div class="sub-card">
              <h4>社区能人服务统计</h4>
              <el-table :data="experts" size="small" stripe>
                <el-table-column prop="name" label="能人" width="80" />
                <el-table-column label="技能" min-width="130">
                  <template #default="{ row }">
                    <span v-for="s in skillList(row.skills)" :key="s" class="skill-tag">{{ s }}</span>
                  </template>
                </el-table-column>
                <el-table-column prop="assigned" label="接单" width="56" />
                <el-table-column prop="finished" label="完成" width="56" />
                <el-table-column label="均分" width="60">
                  <template #default="{ row }">{{ row.avg_rating || '—' }}</template>
                </el-table-column>
                <el-table-column label="状态" width="70">
                  <template #default="{ row }">
                    <el-tag size="small" :type="row.status === '在岗' ? 'success' : 'info'">{{ row.status }}</el-tag>
                  </template>
                </el-table-column>
              </el-table>
            </div>
          </div>
        </el-tab-pane>
      </el-tabs>
    </div>

    <!-- 驳回弹窗 -->
    <el-dialog v-model="rejectDialog" title="驳回求助" width="480px">
      <div v-if="currentRow" class="dialog-tip">
        <b>{{ currentRow.title }}</b>
        <span class="muted"> · {{ currentRow.requester_name }} · {{ currentRow.category }}</span>
      </div>
      <el-form label-width="88px">
        <el-form-item label="驳回原因">
          <el-input v-model="rejectForm.reason" type="textarea" :rows="3" maxlength="300"
                    placeholder="请写明驳回原因，居民端会看到（必填）" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="rejectDialog = false">取消</el-button>
        <el-button type="danger" :disabled="saving" @click="submitReject">确认驳回</el-button>
      </template>
    </el-dialog>

    <!-- 兜底派单弹窗 -->
    <el-dialog v-model="dispatchDialog" title="超时兜底派单" width="520px">
      <div v-if="currentRow" class="dialog-tip">
        <b>{{ currentRow.title }}</b>
        <span class="muted"> · 类型 {{ currentRow.category }} · 已超过 15 分钟无人接单</span>
      </div>
      <el-form label-width="88px">
        <el-form-item label="求助类型">
          <el-tag>{{ currentRow ? currentRow.category : '' }}</el-tag>
        </el-form-item>
        <el-form-item label="选择能人">
          <el-select v-model="dispatchForm.expertId" placeholder="仅展示具备对应技能的能人" style="width:100%">
            <el-option v-for="e in dispatchCandidates" :key="e.id"
                       :label="e.name + '（' + e.skills + '）'" :value="e.id" />
          </el-select>
          <div v-if="!dispatchCandidates.length" class="muted" style="margin-top:6px">
            当前没有在岗且具备「{{ currentRow ? currentRow.category : '' }}」技能的能人
          </div>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dispatchDialog = false">取消</el-button>
        <el-button type="primary" :disabled="saving || !dispatchCandidates.length" @click="submitDispatch">确认兜底派单</el-button>
      </template>
    </el-dialog>

    <!-- 公共报修：管理员受理派网格员 -->
    <el-dialog v-model="gridDispatchDialog" title="受理公共报修并派给网格员" width="520px">
      <div v-if="currentRow" class="dialog-tip">
        <b>{{ currentRow.title }}</b>
        <span class="muted"> · {{ currentRow.address || '—' }}</span>
        <div v-if="currentRow.content" class="muted" style="margin-top:4px">{{ currentRow.content }}</div>
        <div v-if="currentRow.before_photo" class="dialog-photo">
          <img :src="photoUrl(currentRow.before_photo)" alt="现场照片" />
        </div>
      </div>
      <el-form label-width="88px">
        <el-form-item label="受理类型"><el-tag type="warning">公共报修</el-tag></el-form-item>
        <el-form-item label="选择网格员">
          <el-select v-model="gridDispatchForm.gridId" placeholder="选择在岗网格员" style="width:100%">
            <el-option v-for="g in grids" :key="g.id"
                       :label="(g.name || g.username) + ' · ' + (g.grid_name || '社区网格') + ' · ' + (g.phone || '')" :value="g.id" />
          </el-select>
          <div v-if="!grids.length" class="muted" style="margin-top:6px">暂无在岗网格员账号</div>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="gridDispatchDialog = false">取消</el-button>
        <el-button type="primary" :disabled="saving || !gridDispatchForm.gridId" @click="submitGridDispatch">确认受理派单</el-button>
      </template>
    </el-dialog>

    <!-- 公共报修：网格员处理完成回传照片 -->
    <el-dialog v-model="gridHandleDialog" title="公共报修处理完成回传" width="540px">
      <div v-if="currentRow" class="dialog-tip">
        <b>{{ currentRow.title }}</b>
        <div class="muted">{{ currentRow.address || '—' }} · {{ currentRow.content || '' }}</div>
        <div v-if="currentRow.before_photo" class="dialog-photo">
          <img :src="photoUrl(currentRow.before_photo)" alt="现场照片" />
          <small>现场照片（随手拍）</small>
        </div>
      </div>
      <el-form label-width="92px">
        <el-form-item label="处理说明">
          <el-input v-model="gridHandleForm.handleNote" type="textarea" :rows="3" maxlength="500"
                    placeholder="例如：已更换灯泡并测试正常；已重新固定地砖并清理现场" />
        </el-form-item>
        <el-form-item label="回传照片">
          <div class="upload-box">
            <input type="file" accept="image/*" @change="onAfterPhoto" />
            <img v-if="gridHandleForm.afterPhoto" :src="photoUrl(gridHandleForm.afterPhoto)" alt="回传照片预览" />
            <span v-else>点击选择处理完成后的现场照片</span>
          </div>
          <div v-if="uploading" class="muted" style="margin-top:5px">照片上传中…</div>
          <button v-if="gridHandleForm.afterPhoto" type="button" class="link-btn" @click="gridHandleForm.afterPhoto = ''">重新上传</button>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="gridHandleDialog = false">取消</el-button>
        <el-button type="primary" :disabled="saving || uploading || !gridHandleForm.afterPhoto" @click="submitGridHandle">提交处理结果</el-button>
      </template>
    </el-dialog>

    <!-- 回访弹窗 -->
    <el-dialog v-model="revisitDialog" title="服务回访" width="480px">
      <div v-if="currentRow" class="dialog-tip">
        <b>{{ currentRow.title }}</b>
        <span class="muted"> · 能人 {{ currentRow.expert_name }} · 居民评分 ★ {{ currentRow.rating || 5 }}</span>
      </div>
      <el-form label-width="88px">
        <el-form-item label="回访结果">
          <el-radio-group v-model="revisitForm.result">
            <el-radio-button label="满意" value="满意" />
            <el-radio-button label="一般" value="一般" />
            <el-radio-button label="不满意" value="不满意" />
          </el-radio-group>
        </el-form-item>
        <el-form-item label="回访备注">
          <el-input v-model="revisitForm.note" type="textarea" :rows="2" maxlength="300" placeholder="记录回访情况（可选）" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="revisitDialog = false">取消</el-button>
        <el-button type="primary" :disabled="saving" @click="submitRevisit">保存回访</el-button>
      </template>
    </el-dialog>

    <!-- 代发求助弹窗（管理员/网格员） -->
    <el-dialog v-model="proxyDialog" title="代发居民求助" width="560px">
      <el-form label-width="92px">
        <el-form-item label="求助老人">
          <el-select v-model="proxyForm.elderlyId" placeholder="选择需要帮助的老人档案" filterable style="width:100%" @change="onProxyElderlyChange">
            <el-option v-for="e in elderlyList" :key="e.id"
                       :label="e.name + (e.address ? ' · ' + e.address : '')" :value="e.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="求助类型">
          <el-radio-group v-model="proxyForm.category">
            <el-radio-button v-for="c in categories" :key="c" :label="c" :value="c" />
          </el-radio-group>
        </el-form-item>
        <el-form-item label="求助标题">
          <el-input v-model="proxyForm.title" maxlength="120" placeholder="例如：厨房水龙头滴水需要维修" />
        </el-form-item>
        <el-form-item label="详细说明">
          <el-input v-model="proxyForm.content" type="textarea" :rows="2" maxlength="500" />
        </el-form-item>
        <el-form-item label="地点 / 时间">
          <el-input v-model="proxyForm.address" placeholder="住址" style="width:60%" />
          <el-input v-model="proxyForm.preferredTime" placeholder="方便时间" style="width:37%;margin-left:3%" />
        </el-form-item>
        <el-form-item label="联系电话">
          <el-input v-model="proxyForm.contactPhone" placeholder="默认取老人档案电话" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="proxyDialog = false">取消</el-button>
        <el-button type="primary" :disabled="saving" @click="submitProxy">提交求助</el-button>
      </template>
    </el-dialog>

    <!-- 能人新增/编辑弹窗 -->
    <el-dialog v-model="expertDialog" :title="expertForm.id ? '编辑社区能人' : '新增社区能人'" width="560px">
      <el-form label-width="88px">
        <el-form-item label="姓名"><el-input v-model="expertForm.name" maxlength="50" /></el-form-item>
        <el-form-item label="手机号"><el-input v-model="expertForm.phone" maxlength="20" /></el-form-item>
        <el-form-item label="能人技能">
          <el-checkbox-group v-model="expertForm.skills">
            <el-checkbox v-for="c in categories" :key="c" :label="c" :value="c">{{ c }}</el-checkbox>
          </el-checkbox-group>
        </el-form-item>
        <el-form-item label="服务区域"><el-input v-model="expertForm.serviceArea" maxlength="100" placeholder="如：幸福里小区" /></el-form-item>
        <el-form-item label="个人简介">
          <el-input v-model="expertForm.intro" type="textarea" :rows="2" maxlength="300" placeholder="如：水电维修 20 年经验" />
        </el-form-item>
        <el-form-item label="状态">
          <el-radio-group v-model="expertForm.status">
            <el-radio-button label="在岗" value="在岗" />
            <el-radio-button label="停用" value="停用" />
          </el-radio-group>
        </el-form-item>
        <el-form-item v-if="!expertForm.id" label="登录账号">
          <span class="muted">保存后自动生成登录账号（nr + 手机号后四位），初始密码 expert123</span>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="expertDialog = false">取消</el-button>
        <el-button type="primary" :disabled="saving" @click="saveExpert">保存</el-button>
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
      loading: false,
      tab: 'flow',
      list: [],
      counts: {},
      summary: {},
      experts: [],
      grids: [],
      categories: [],
      statusFilter: '',
      keyword: '',
      statusList: ['待审核', '待接单', '服务中', '待确认', '已完成', '已驳回'],
      now: Date.now(),
      currentRow: null,
      saving: false,
      rejectDialog: false,
      rejectForm: { reason: '' },
      dispatchDialog: false,
      dispatchForm: { expertId: null },
      gridDispatchDialog: false,
      gridDispatchForm: { gridId: null },
      gridHandleDialog: false,
      gridHandleForm: { handleNote: '', afterPhoto: '' },
      uploading: false,
      revisitDialog: false,
      revisitForm: { result: '满意', note: '' },
      proxyDialog: false,
      proxyForm: { elderlyId: null, category: '维修', title: '', content: '', address: '', preferredTime: '', contactPhone: '' },
      elderlyList: [],
      expertDialog: false,
      expertForm: { id: 0, name: '', phone: '', skills: [], serviceArea: '', intro: '', status: '在岗' }
    };
  },
  computed: {
    isAdmin() {
      const u = store.user || {};
      if (u.role) { return u.role === 'ADMIN'; }
      try {
        const saved = JSON.parse(sessionStorage.getItem('radmin_user') || '{}');
        return saved.role === 'ADMIN';
      } catch (e) { return false; }
    },
    myId() {
      const u = store.user || {};
      if (u.id) { return Number(u.id); }
      try {
        const saved = JSON.parse(sessionStorage.getItem('radmin_user') || '{}');
        return Number(saved.id || 0);
      } catch (e) { return 0; }
    },
    filtered() {
      const kw = (this.keyword || '').trim();
      if (!kw) { return this.list; }
      return this.list.filter(r =>
        [r.request_no, r.title, r.requester_name, r.contact_phone, r.proxy_by, r.category, r.expert_name, r.grid_name]
          .some(v => String(v || '').includes(kw)));
    },
    dispatchCandidates() {
      if (!this.currentRow) { return []; }
      const cat = this.currentRow.category;
      return this.experts.filter(e => e.status === '在岗' && this.skillList(e.skills).includes(cat));
    },
    completionRate() {
      const total = Number(this.summary.total || 0);
      const done = Number(this.summary.done || 0);
      return total > 0 ? Math.round(done / total * 100) : 0;
    },
    categoryStats() {
      return this.summary.categoryStats || [];
    }
  },
  mounted() {
    this.load();
    this._timer = setInterval(() => { this.now = Date.now(); }, 1000);
  },
  beforeUnmount() {
    clearInterval(this._timer);
  },
  methods: {
    skillList(raw) {
      return String(raw || '').split(/[,，]/).map(s => s.trim()).filter(Boolean);
    },
    barWidth(total) {
      const max = Math.max(1, ...this.categoryStats.map(c => Number(c.total || 0)));
      return Math.round(Number(total || 0) / max * 100);
    },
    dur(sec) {
      const s = Number(sec || 0);
      if (!s) { return '—'; }
      if (s < 3600) { return Math.round(s / 60) + ' 分钟'; }
      return (s / 3600).toFixed(1) + ' 小时';
    },
    statusType(s) {
      if (s === '已完成') { return 'success'; }
      if (s === '已驳回') { return 'danger'; }
      if (s === '待审核') { return 'info'; }
      if (s === '待接单') { return 'warning'; }
      return 'primary';
    },
    statusHint(s) {
      if (s === '服务中') { return '等待能人上门并上传记录'; }
      if (s === '待确认') { return '等待居民确认评价'; }
      return '—';
    },
    photoUrl(url) {
      if (!url) { return ''; }
      if (/^https?:\/\//i.test(url) || url.startsWith('/')) { return url; }
      if (process.env.NODE_ENV !== 'production') { return '/WarmVillage/ruser/' + url; }
      const m = window.location.pathname.match(/^(.*?\/)(radmin|ruser)\//);
      return m ? (m[1] + 'ruser/' + url) : ('/WarmVillage/ruser/' + url);
    },
    isMyGridTask(row) {
      return !!(row && row.is_public_repair && row.status === '服务中'
        && Number(row.grid_id) === Number(this.myId));
    },
    deadline(row) {
      return Number(row._deadline || 0);
    },
    overdue(row) {
      if (row.status !== '待接单') { return false; }
      return this.now >= this.deadline(row);
    },
    countdown(row) {
      const sec = Math.max(0, Math.ceil((this.deadline(row) - this.now) / 1000));
      return String(Math.floor(sec / 60)).padStart(2, '0') + ':' + String(sec % 60).padStart(2, '0');
    },
    async load() {
      this.loading = true;
      try {
        const res = await api.get('/admin/neighbor/requests', { status: this.statusFilter });
        const d = res.data || {};
        this.list = (d.list || []).map(r => ({ ...r, _deadline: Date.now() + Number(r.remain_seconds || 0) * 1000 }));
        this.counts = d.counts || {};
        this.summary = d.summary || {};
        this.experts = d.experts || [];
        this.grids = d.grids || [];
        this.categories = d.categories || [];
      } catch (e) {
        this.$message.error(e.message);
      } finally {
        this.loading = false;
      }
    },
    async approve(row) {
      try {
        await this.$confirm('审核通过后进入待接单，社区能人可按技能接单。确定通过？', '审核通过', { type: 'info' });
      } catch (e) { return; }
      try {
        const res = await api.post('/admin/neighbor/action', { action: 'review', id: row.id, decision: 'approve' });
        this.$message.success(res.msg || '审核通过');
        await this.load();
      } catch (e) { this.$message.error(e.message); }
    },
    openReject(row) {
      this.currentRow = row;
      this.rejectForm = { reason: '' };
      this.rejectDialog = true;
    },
    async submitReject() {
      if (!(this.rejectForm.reason || '').trim()) { this.$message.warning('请填写驳回原因'); return; }
      this.saving = true;
      try {
        const res = await api.post('/admin/neighbor/action', {
          action: 'review', id: this.currentRow.id, decision: 'reject', reason: this.rejectForm.reason
        });
        this.$message.success(res.msg || '已驳回');
        this.rejectDialog = false;
        await this.load();
      } catch (e) { this.$message.error(e.message); } finally { this.saving = false; }
    },
    openDispatch(row) {
      this.currentRow = row;
      const first = this.experts.find(e => e.status === '在岗' && this.skillList(e.skills).includes(row.category));
      this.dispatchForm = { expertId: first ? first.id : null };
      this.dispatchDialog = true;
    },
    async submitDispatch() {
      if (!this.dispatchForm.expertId) { this.$message.warning('请选择能人'); return; }
      this.saving = true;
      try {
        const res = await api.post('/admin/neighbor/action', {
          action: 'dispatch', id: this.currentRow.id, expertId: this.dispatchForm.expertId
        });
        this.$message.success(res.msg || '已兜底派单');
        this.dispatchDialog = false;
        await this.load();
      } catch (e) { this.$message.error(e.message); } finally { this.saving = false; }
    },
    openGridDispatch(row) {
      this.currentRow = row;
      this.gridDispatchForm = { gridId: this.grids.length ? this.grids[0].id : null };
      this.gridDispatchDialog = true;
    },
    async submitGridDispatch() {
      if (!this.gridDispatchForm.gridId) { this.$message.warning('请选择网格员'); return; }
      this.saving = true;
      try {
        const res = await api.post('/admin/neighbor/action', {
          action: 'public/dispatch', id: this.currentRow.id, gridId: this.gridDispatchForm.gridId
        });
        if (res.code && res.code !== 0) { throw new Error(res.msg || '派单失败'); }
        this.$message.success(res.msg || '已受理并派给网格员');
        this.gridDispatchDialog = false;
        await this.load();
      } catch (e) { this.$message.error(e.message); } finally { this.saving = false; }
    },
    openGridHandle(row) {
      this.currentRow = row;
      this.gridHandleForm = { handleNote: '', afterPhoto: '' };
      this.gridHandleDialog = true;
    },
    async onAfterPhoto(e) {
      const file = e.target.files && e.target.files[0];
      e.target.value = '';
      if (!file) { return; }
      if (!/^image\//.test(file.type)) { this.$message.warning('请选择图片文件（jpg/png）'); return; }
      if (file.size > 5 * 1024 * 1024) { this.$message.warning('图片不能超过 5MB'); return; }
      const fd = new FormData();
      fd.append('file', file);
      this.uploading = true;
      try {
        const res = await api.post('/upload', fd);
        if (res.code && res.code !== 0) { throw new Error(res.msg || '照片上传失败'); }
        this.gridHandleForm.afterPhoto = (res.data && res.data.url) || '';
        if (!this.gridHandleForm.afterPhoto) { throw new Error('照片上传失败，请重试'); }
        this.$message.success('回传照片已上传');
      } catch (err) {
        this.$message.error(err.message || '照片上传失败');
      } finally {
        this.uploading = false;
      }
    },
    async submitGridHandle() {
      if (!this.gridHandleForm.afterPhoto) { this.$message.warning('请上传处理完成后的现场照片'); return; }
      if (this.saving || this.uploading) { return; }
      this.saving = true;
      try {
        const res = await api.post('/admin/neighbor/action', {
          action: 'public/handle', id: this.currentRow.id,
          afterPhoto: this.gridHandleForm.afterPhoto, handleNote: this.gridHandleForm.handleNote
        });
        if (res.code && res.code !== 0) { throw new Error(res.msg || '回传失败'); }
        this.$message.success(res.msg || '处理结果与照片已回传');
        this.gridHandleDialog = false;
        await this.load();
      } catch (e) { this.$message.error(e.message); } finally { this.saving = false; }
    },
    openRevisit(row) {
      this.currentRow = row;
      this.revisitForm = { result: row.revisit_result || '满意', note: row.revisit_note || '' };
      this.revisitDialog = true;
    },
    async submitRevisit() {
      this.saving = true;
      try {
        const res = await api.post('/admin/neighbor/action', {
          action: 'revisit', id: this.currentRow.id, result: this.revisitForm.result, note: this.revisitForm.note
        });
        this.$message.success(res.msg || '回访已保存');
        this.revisitDialog = false;
        await this.load();
      } catch (e) { this.$message.error(e.message); } finally { this.saving = false; }
    },
    async openProxy() {
      this.proxyForm = {
        elderlyId: null, category: '维修', title: '', content: '', address: '', preferredTime: '', contactPhone: ''
      };
      this.proxyDialog = true;
      if (!this.elderlyList.length) {
        try {
          const res = await api.get('/admin/elderly');
          this.elderlyList = res.data || [];
        } catch (e) { this.$message.error(e.message); }
      }
    },
    onProxyElderlyChange() {
      const e = this.elderlyList.find(x => x.id === this.proxyForm.elderlyId);
      if (e) {
        this.proxyForm.address = e.address || '';
        this.proxyForm.contactPhone = e.phone || '';
      }
    },
    async submitProxy() {
      if (!this.proxyForm.elderlyId) { this.$message.warning('请选择求助老人'); return; }
      if (!(this.proxyForm.title || '').trim()) { this.$message.warning('请填写求助标题'); return; }
      this.saving = true;
      try {
        const res = await api.post('/admin/neighbor/action', { action: 'proxy/create', ...this.proxyForm });
        this.$message.success('已代发求助，等待管理员审核');
        this.proxyDialog = false;
        await this.load();
      } catch (e) { this.$message.error(e.message); } finally { this.saving = false; }
    },
    openExpert(row) {
      if (row) {
        this.expertForm = {
          id: row.id, name: row.name, phone: row.phone || '', skills: this.skillList(row.skills),
          serviceArea: row.service_area || '', intro: row.intro || '', status: row.status
        };
      } else {
        this.expertForm = { id: 0, name: '', phone: '', skills: ['维修'], serviceArea: '幸福里小区', intro: '', status: '在岗' };
      }
      this.expertDialog = true;
    },
    async saveExpert() {
      const f = this.expertForm;
      if (!f.name.trim()) { this.$message.warning('请填写能人姓名'); return; }
      if (!f.phone.trim()) { this.$message.warning('请填写手机号'); return; }
      if (!f.skills.length) { this.$message.warning('请至少选择一项技能'); return; }
      this.saving = true;
      try {
        const res = await api.post('/admin/neighbor/action', { action: 'expert/save', ...f });
        this.expertDialog = false;
        if (!f.id && res.data && res.data.username) {
          this.$alert('能人登录账号：' + res.data.username + '，初始密码：' + res.data.initialPassword
            + '。请转告能人在居民端登录接单。', '能人账号已创建', { confirmButtonText: '知道了' }).catch(() => {});
        } else {
          this.$message.success(res.msg || '已保存');
        }
        await this.load();
      } catch (e) { this.$message.error(e.message); } finally { this.saving = false; }
    },
    async toggleExpert(row) {
      const status = row.status === '在岗' ? '停用' : '在岗';
      if (status === '停用') {
        try {
          await this.$confirm('停用后该能人将无法登录接单，确定停用？', '停用能人', { type: 'warning' });
        } catch (e) { return; }
      }
      try {
        const res = await api.post('/admin/neighbor/action', { action: 'expert/status', id: row.id, status });
        this.$message.success(res.msg || '已更新');
        await this.load();
      } catch (e) { this.$message.error(e.message); }
    }
  }
};
</script>

<style scoped>
.mono { font-family: ui-monospace, Menlo, Consolas, monospace; font-size: 12px; letter-spacing: .2px; }
.countdown { margin-top: 4px; font-size: 11.5px; color: #b3702a; font-variant-numeric: tabular-nums; }
.countdown.danger { color: #c0453d; font-weight: 700; }
.reject-note { margin-top: 4px; font-size: 11.5px; color: #b04a44; line-height: 1.5; }
.record-text { margin-top: 3px; font-size: 12px; color: #2c6350; line-height: 1.55; }
.revisit-text { margin-top: 4px; font-size: 12px; color: #8a6524; line-height: 1.5; }
.tip-small { font-size: 11px; margin-top: 3px; }
.skill-tag { display: inline-block; margin: 1px 4px 1px 0; padding: 1px 7px; border-radius: 6px; background: #eaf5ef; color: #24755a; font-size: 11.5px; }
.dialog-tip { margin-bottom: 14px; padding: 10px 12px; border-radius: 10px; background: #f5f8fa; font-size: 13px; line-height: 1.6; }
.photo-line { display: flex; align-items: center; gap: 8px; margin-top: 6px; }
.thumb { width: 84px; height: 58px; object-fit: cover; border-radius: 7px; border: 1px solid #dbe7e1; display: block; }
.dialog-photo { margin-top: 8px; }
.dialog-photo img { max-width: 100%; max-height: 170px; border-radius: 10px; display: block; border: 1px solid #dbe7e1; }
.dialog-photo small { display: block; margin-top: 4px; color: #7f9088; font-size: 11.5px; }
.upload-box { position: relative; width: 100%; min-height: 88px; display: flex; align-items: center; justify-content: center; overflow: hidden; padding: 8px; border: 1.5px dashed #b9d4c8; border-radius: 10px; background: #f8fcfa; color: #4a8571; font-size: 13px; cursor: pointer; }
.upload-box input { position: absolute; inset: 0; opacity: 0; cursor: pointer; }
.upload-box img { max-width: 100%; max-height: 150px; border-radius: 8px; display: block; }
.link-btn { margin-top: 6px; padding: 0; border: none; background: none; color: #2f7a60; font-size: 12px; cursor: pointer; text-decoration: underline; }
.metric-grid { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 12px; margin-bottom: 16px; }
.metric { padding: 14px 16px; border-radius: 14px; background: #f8fbfa; border: 1px solid #e5efea; }
.metric span { display: block; font-size: 12px; color: #7f9088; margin-bottom: 4px; }
.metric b { font-size: 22px; color: #1f5f6f; }
.stats-two { display: grid; grid-template-columns: minmax(0, 1fr) minmax(0, 1.25fr); gap: 16px; }
.sub-card { padding: 16px; border-radius: 14px; border: 1px solid #e5efea; background: #fff; }
.sub-card h4 { margin: 0 0 12px; font-size: 14.5px; color: #25443a; }
.cat-row { margin-bottom: 13px; }
.cat-row-head { display: flex; justify-content: space-between; align-items: baseline; gap: 8px; font-size: 13px; color: #3d5449; margin-bottom: 5px; }
.cat-bar { height: 8px; border-radius: 999px; background: #edf3f0; overflow: hidden; }
.cat-bar i { display: block; height: 100%; border-radius: 999px; background: linear-gradient(90deg, #4aa886, #2f8a72); }
@media (max-width: 1100px) {
  .stats-two { grid-template-columns: 1fr; }
}
</style>
