<template>
  <div class="dashboard-page">
    <PageHeader
      title="Tổng quan hoạt động"
      description="Bảng điều khiển thông minh theo dõi điểm danh, thi cử và sinh viên trong học kỳ"
    >
      <template #actions>
        <el-button plain :loading="refreshing" @click="loadDashboardData">
          <el-icon><Refresh /></el-icon>
          <span>Làm mới số liệu</span>
        </el-button>
        <el-button type="success" @click="$router.push('/attendance?action=new')">
          <el-icon><Plus /></el-icon>
          <span>Mở điểm danh mới</span>
        </el-button>
      </template>
    </PageHeader>

    <div class="dashboard-content" v-loading="loading">
      <!-- Row 1: 4 Key Stat Cards -->
      <div class="dashboard-grid-4">
        <StatCard
          variant="icon"
          label="Lớp học phần"
          :value="summary?.totalCourseSections || 0"
          subLabel="Đang phụ trách giảng dạy"
          iconBg="var(--c-primary)"
          :icon="Management"
          @click="$router.push('/attendance')"
        />

        <StatCard
          variant="icon"
          label="Tổng sinh viên"
          :value="summary?.totalStudents || 0"
          subLabel="Trong các lớp học phần"
          iconBg="var(--c-info)"
          :icon="UserFilled"
          @click="$router.push('/catalog/students')"
        />

        <StatCard
          variant="icon"
          label="Tỷ lệ có mặt"
          :value="`${summary?.overallAttendanceRate || 100}%`"
          subLabel="Trung bình toàn bộ các buổi"
          iconBg="var(--c-success)"
          :icon="Calendar"
          @click="$router.push('/attendance')"
        />

        <StatCard
          variant="icon"
          label="Nguy cơ cấm thi"
          :value="summary?.attendanceRiskStudents.length || 0"
          subLabel="Vắng >= 15% hoặc bị cấm thi"
          iconBg="var(--c-danger)"
          :icon="Warning"
          @click="scrollToRiskTable"
        />
      </div>

      <!-- Row 2: Charts Grid -->
      <div class="dashboard-charts-grid">
        <!-- Chart 1: Attendance Trend Line Chart -->
        <div class="chart-card trend-card">
          <div class="card-header">
            <div class="header-left">
              <h3>Xu hướng chuyên cần gần đây</h3>
              <p>Tỷ lệ có mặt, đi trễ và vắng mặt qua các buổi học gần nhất</p>
            </div>
          </div>
          <div ref="trendChartRef" class="chart-canvas"></div>
        </div>

        <!-- Chart 2: Status Donut Chart -->
        <div class="chart-card donut-card">
          <div class="card-header">
            <div class="header-left">
              <h3>Cơ cấu trạng thái điểm danh</h3>
              <p>Phân bố tỷ lệ điểm danh tích luỹ</p>
            </div>
          </div>
          <div ref="statusChartRef" class="chart-canvas"></div>
        </div>
      </div>

      <!-- Row 3: Score Distribution & Quick Actions -->
      <div class="dashboard-row-3">
        <!-- Chart 3: Exam Score Distribution Bar Chart -->
        <div class="chart-card score-card">
          <div class="card-header">
            <div class="header-left">
              <h3>Phân bố phổ điểm bài thi</h3>
              <p>Thống kê số lượng thí sinh theo các khoảng điểm đạt được</p>
            </div>
          </div>
          <div ref="scoreChartRef" class="chart-canvas"></div>
        </div>

        <!-- Quick Access Box -->
        <div class="quick-card">
          <div class="card-header">
            <div class="header-left">
              <h3>Truy cập nhanh</h3>
              <p>Các tính năng trọng tâm</p>
            </div>
          </div>
          <div class="quick-buttons-list">
            <div class="quick-btn-item" @click="$router.push('/attendance')">
              <div class="quick-btn-icon bg-green"><el-icon><Calendar /></el-icon></div>
              <div class="quick-btn-text">
                <span class="title">Phòng điểm danh QR</span>
                <span class="sub">Tạo buổi, chiếu QR & rà soát</span>
              </div>
            </div>

            <div class="quick-btn-item" @click="$router.push('/exams')">
              <div class="quick-btn-icon bg-blue"><el-icon><DocumentChecked /></el-icon></div>
              <div class="quick-btn-text">
                <span class="title">Bài thi & Giám sát Live</span>
                <span class="sub">Soạn đề, giám sát chống gian lận</span>
              </div>
            </div>

            <div class="quick-btn-item" @click="$router.push('/history')">
              <div class="quick-btn-icon bg-cyan"><el-icon><FolderOpened /></el-icon></div>
              <div class="quick-btn-text">
                <span class="title">Lịch sử & Báo cáo</span>
                <span class="sub">Cây phân cấp & xuất Excel/Word/PDF</span>
              </div>
            </div>

            <div class="quick-btn-item" @click="$router.push('/catalog/students')">
              <div class="quick-btn-icon bg-violet"><el-icon><UserFilled /></el-icon></div>
              <div class="quick-btn-text">
                <span class="title">Danh sách sinh viên</span>
                <span class="sub">Import Excel & quản lý lớp</span>
              </div>
            </div>
          </div>
        </div>
      </div>

      <!-- Row 4: Attendance Risk Warning Table -->
      <div ref="riskTableRef" class="risk-table-card">
        <div class="card-header">
          <div class="header-left">
            <div class="title-with-badge">
              <el-icon color="#ef4444" size="20"><Warning /></el-icon>
              <h3>Cảnh báo chuyên cần & Nguy cơ cấm thi</h3>
              <el-tag type="danger" size="small" effect="dark">
                {{ summary?.attendanceRiskStudents.length || 0 }} sinh viên
              </el-tag>
            </div>
            <p>Danh sách sinh viên vắng nhiều (>= 15%) hoặc đã bị hệ thống ghi nhận cấm thi</p>
          </div>
        </div>

        <el-table
          :data="summary?.attendanceRiskStudents || []"
          stripe
          border
          style="width: 100%"
          empty-text="Hiện không có sinh viên nào có nguy cơ cấm thi"
        >
          <el-table-column prop="studentCode" label="MSSV" width="130">
            <template #default="{ row }">
              <strong>{{ row.studentCode }}</strong>
            </template>
          </el-table-column>

          <el-table-column prop="fullName" label="Họ và tên" min-width="180" />

          <el-table-column prop="courseSectionName" label="Lớp học phần" min-width="200" />

          <el-table-column prop="absenceCount" label="Số buổi vắng" width="120" align="center">
            <template #default="{ row }">
              <span class="danger-count">{{ row.absenceCount }} buổi</span>
            </template>
          </el-table-column>

          <el-table-column prop="attendanceScore" label="Điểm CC" width="100" align="center">
            <template #default="{ row }">
              <strong :class="{ 'low-score': row.attendanceScore < 5 }">{{ row.attendanceScore }}</strong>
            </template>
          </el-table-column>

          <el-table-column prop="warningLevel" label="Mức độ cảnh báo" width="160" align="center">
            <template #default="{ row }">
              <el-tag
                v-if="row.banned"
                type="danger"
                effect="dark"
                size="small"
              >
                CẤM THI
              </el-tag>
              <el-tag
                v-else-if="row.warningLevel === 'RED'"
                type="danger"
                size="small"
              >
                Báo động đỏ
              </el-tag>
              <el-tag
                v-else-if="row.warningLevel === 'YELLOW'"
                type="warning"
                size="small"
              >
                Cảnh báo vàng
              </el-tag>
              <el-tag v-else type="success" size="small">Bình thường</el-tag>
            </template>
          </el-table-column>

          <el-table-column prop="banOverride" label="Miễn cấm thi" width="130" align="center">
            <template #default="{ row }">
              <el-tag v-if="row.banOverride" type="success" size="small">Đã miễn</el-tag>
              <span v-else style="color: var(--c-text-muted)">Không</span>
            </template>
          </el-table-column>

          <el-table-column label="Thao tác" width="150" align="center" fixed="right">
            <template #default>
              <el-button
                size="small"
                type="primary"
                plain
                @click="$router.push(`/attendance`)"
              >
                Xem chi tiết
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted, onBeforeUnmount, nextTick } from 'vue';
import { ElMessage } from 'element-plus';
import {
  Calendar,
  DocumentChecked,
  Management,
  Warning,
  Plus,
  Refresh,
  UserFilled,
  FolderOpened,
} from '@element-plus/icons-vue';
import PageHeader from '@/components/ui/PageHeader.vue';
import StatCard from '@/components/ui/StatCard.vue';
import { getDashboardSummary, type DashboardSummaryDto } from '@/api/dashboard';
import * as echarts from 'echarts';

const loading = ref(false);
const refreshing = ref(false);
const summary = ref<DashboardSummaryDto | null>(null);

const trendChartRef = ref<HTMLDivElement | null>(null);
const statusChartRef = ref<HTMLDivElement | null>(null);
const scoreChartRef = ref<HTMLDivElement | null>(null);
const riskTableRef = ref<HTMLDivElement | null>(null);

let trendChart: echarts.ECharts | null = null;
let statusChart: echarts.ECharts | null = null;
let scoreChart: echarts.ECharts | null = null;

async function loadDashboardData() {
  loading.value = true;
  refreshing.value = true;
  try {
    summary.value = await getDashboardSummary();
    await nextTick();
    renderCharts();
  } catch (err: any) {
    ElMessage.error(err.response?.data?.message || 'Không thể tải số liệu tổng quan');
  } finally {
    loading.value = false;
    refreshing.value = false;
  }
}

function renderCharts() {
  if (!summary.value) return;

  // 1. Attendance Trend Line Chart
  if (trendChartRef.value) {
    if (!trendChart) trendChart = echarts.init(trendChartRef.value);

    const trends = summary.value.recentAttendanceTrend || [];
    const labels = trends.map((t) => t.title || `Buổi #${t.sessionNo}`);
    const presentData = trends.map((t) => t.presentRate);
    const lateData = trends.map((t) => t.lateRate);
    const absentData = trends.map((t) => t.absentRate);

    trendChart.setOption({
      tooltip: {
        trigger: 'axis',
        valueFormatter: (val: any) => `${val}%`,
      },
      legend: {
        data: ['Có mặt', 'Đi trễ', 'Vắng mặt'],
        bottom: 0,
      },
      grid: {
        left: '3%',
        right: '4%',
        bottom: '12%',
        top: '8%',
        containLabel: true,
      },
      xAxis: {
        type: 'category',
        data: labels.length > 0 ? labels : ['Chưa có buổi học'],
        axisLine: { lineStyle: { color: '#e2e8f0' } },
        axisLabel: { color: '#64748b' },
      },
      yAxis: {
        type: 'value',
        max: 100,
        axisLabel: { formatter: '{value}%', color: '#64748b' },
        splitLine: { lineStyle: { color: '#f1f5f9' } },
      },
      series: [
        {
          name: 'Có mặt',
          type: 'line',
          smooth: true,
          data: presentData,
          color: '#10b981',
          areaStyle: {
            color: new echarts.graphic.LinearGradient(0, 0, 0, 1, [
              { offset: 0, color: 'rgba(16, 185, 129, 0.25)' },
              { offset: 1, color: 'rgba(16, 185, 129, 0.0)' },
            ]),
          },
        },
        {
          name: 'Đi trễ',
          type: 'line',
          smooth: true,
          data: lateData,
          color: '#f59e0b',
        },
        {
          name: 'Vắng mặt',
          type: 'line',
          smooth: true,
          data: absentData,
          color: '#ef4444',
        },
      ],
    });
  }

  // 2. Status Donut Chart
  if (statusChartRef.value) {
    if (!statusChart) statusChart = echarts.init(statusChartRef.value);

    const dist = summary.value.statusDistribution || {};
    const donutData = [
      { name: 'Có mặt', value: dist.PRESENT || 0, itemStyle: { color: '#10b981' } },
      { name: 'Đi trễ', value: dist.LATE || 0, itemStyle: { color: '#f59e0b' } },
      { name: 'Có phép', value: dist.EXCUSED || 0, itemStyle: { color: '#3b82f6' } },
      { name: 'Không phép', value: dist.UNEXCUSED || 0, itemStyle: { color: '#ef4444' } },
      { name: 'Chờ duyệt', value: dist.PENDING || 0, itemStyle: { color: '#94a3b8' } },
    ];

    statusChart.setOption({
      tooltip: {
        trigger: 'item',
        formatter: '{b}: {c} lượt ({d}%)',
      },
      legend: {
        bottom: 0,
      },
      series: [
        {
          name: 'Điểm danh',
          type: 'pie',
          radius: ['45%', '72%'],
          center: ['50%', '45%'],
          avoidLabelOverlap: false,
          itemStyle: {
            borderRadius: 6,
            borderColor: '#fff',
            borderWidth: 2,
          },
          label: {
            show: false,
            position: 'center',
          },
          emphasis: {
            label: {
              show: true,
              fontSize: 16,
              fontWeight: 'bold',
            },
          },
          data: donutData,
        },
      ],
    });
  }

  // 3. Exam Score Distribution Bar Chart
  if (scoreChartRef.value) {
    if (!scoreChart) scoreChart = echarts.init(scoreChartRef.value);

    const scDist = summary.value.examScoreDistribution || {};
    const categories = ['< 4.0', '4.0 - 5.4', '5.5 - 6.9', '7.0 - 8.4', '8.5 - 10.0'];
    const values = categories.map((c) => scDist[c] || 0);

    scoreChart.setOption({
      tooltip: {
        trigger: 'axis',
        axisPointer: { type: 'shadow' },
      },
      grid: {
        left: '3%',
        right: '4%',
        bottom: '8%',
        top: '8%',
        containLabel: true,
      },
      xAxis: {
        type: 'category',
        data: categories,
        axisLine: { lineStyle: { color: '#e2e8f0' } },
        axisLabel: { color: '#64748b' },
      },
      yAxis: {
        type: 'value',
        minInterval: 1,
        axisLabel: { color: '#64748b' },
        splitLine: { lineStyle: { color: '#f1f5f9' } },
      },
      series: [
        {
          name: 'Số bài nộp',
          type: 'bar',
          data: values,
          barWidth: '40%',
          itemStyle: {
            borderRadius: [6, 6, 0, 0],
            color: new echarts.graphic.LinearGradient(0, 0, 0, 1, [
              { offset: 0, color: '#06b6d4' },
              { offset: 1, color: '#0ea5e9' },
            ]),
          },
        },
      ],
    });
  }
}

function scrollToRiskTable() {
  if (riskTableRef.value) {
    riskTableRef.value.scrollIntoView({ behavior: 'smooth' });
  }
}

function handleResize() {
  trendChart?.resize();
  statusChart?.resize();
  scoreChart?.resize();
}

onMounted(() => {
  loadDashboardData();
  window.addEventListener('resize', handleResize);
});

onBeforeUnmount(() => {
  window.removeEventListener('resize', handleResize);
  trendChart?.dispose();
  statusChart?.dispose();
  scoreChart?.dispose();
});
</script>

<style scoped lang="scss">
.dashboard-page {
  padding-bottom: 40px;
}

.dashboard-content {
  padding: 24px;
  display: flex;
  flex-direction: column;
  gap: 20px;
  max-width: var(--content-max);
}

.dashboard-grid-4 {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 20px;

  @media (max-width: 1100px) {
    grid-template-columns: repeat(2, 1fr);
  }
  @media (max-width: 640px) {
    grid-template-columns: 1fr;
  }
}

.dashboard-charts-grid {
  display: grid;
  grid-template-columns: 2fr 1fr;
  gap: 20px;

  @media (max-width: 1024px) {
    grid-template-columns: 1fr;
  }
}

.dashboard-row-3 {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 20px;

  @media (max-width: 1024px) {
    grid-template-columns: 1fr;
  }
}

.chart-card {
  background: var(--c-surface);
  border: 1px solid var(--c-border);
  border-radius: var(--r-md);
  padding: 20px;
  display: flex;
  flex-direction: column;

  .card-header {
    margin-bottom: 16px;

    .header-left {
      h3 {
        margin: 0 0 4px 0;
        font-size: 16px;
        color: var(--c-text-primary);
      }
      p {
        margin: 0;
        font-size: 13px;
        color: var(--c-text-muted);
      }
    }
  }

  .chart-canvas {
    width: 100%;
    height: 300px;
  }
}

.quick-card {
  background: var(--c-surface);
  border: 1px solid var(--c-border);
  border-radius: var(--r-md);
  padding: 20px;
  display: flex;
  flex-direction: column;

  .card-header {
    margin-bottom: 16px;
    h3 { margin: 0 0 4px 0; font-size: 16px; color: var(--c-text-primary); }
    p { margin: 0; font-size: 13px; color: var(--c-text-muted); }
  }

  .quick-buttons-list {
    display: flex;
    flex-direction: column;
    gap: 12px;
  }

  .quick-btn-item {
    display: flex;
    align-items: center;
    gap: 14px;
    padding: 12px 14px;
    background: var(--c-bg);
    border: 1px solid var(--c-border);
    border-radius: var(--r-sm);
    cursor: pointer;
    transition: all 0.2s ease;

    &:hover {
      border-color: var(--c-primary);
      transform: translateX(4px);
    }

    .quick-btn-icon {
      width: 40px;
      height: 40px;
      border-radius: 10px;
      display: flex;
      align-items: center;
      justify-content: center;
      color: white;
      font-size: 20px;

      &.bg-green { background: #10b981; }
      &.bg-blue { background: #3b82f6; }
      &.bg-cyan { background: #06b6d4; }
      &.bg-violet { background: #8b5cf6; }
    }

    .quick-btn-text {
      display: flex;
      flex-direction: column;
      .title { font-weight: 600; font-size: 14px; color: var(--c-text-primary); }
      .sub { font-size: 12px; color: var(--c-text-muted); }
    }
  }
}

.risk-table-card {
  background: var(--c-surface);
  border: 1px solid var(--c-border);
  border-radius: var(--r-md);
  padding: 20px;

  .card-header {
    margin-bottom: 16px;

    .title-with-badge {
      display: flex;
      align-items: center;
      gap: 10px;
      margin-bottom: 4px;

      h3 {
        margin: 0;
        font-size: 16px;
        color: var(--c-text-primary);
      }
    }

    p {
      margin: 0;
      font-size: 13px;
      color: var(--c-text-muted);
    }
  }

  .danger-count {
    color: var(--c-danger);
    font-weight: 600;
  }

  .low-score {
    color: var(--c-danger);
  }
}
</style>
