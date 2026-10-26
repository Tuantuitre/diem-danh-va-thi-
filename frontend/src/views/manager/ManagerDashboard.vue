<template>
  <div class="manager-dashboard-page">
    <PageHeader
      :title="`Bảng điều khiển — ${stats?.facultyName || 'Khoa'}`"
      :description="`Thống kê toàn diện về giảng viên, lớp dạy, sinh viên và kết quả học tập của ${stats?.facultyName || 'Khoa'}`"
    >
      <template #actions>
        <el-button plain :loading="loading" @click="loadData">
          <el-icon><Refresh /></el-icon>
          <span>Làm mới số liệu</span>
        </el-button>
      </template>
    </PageHeader>

    <div class="content-body" v-loading="loading">
      <!-- 4 Stat Cards -->
      <div class="stats-grid">
        <div class="kpi-card" @click="$router.push('/manager/classes')">
          <div class="kpi-icon-wrap bg-teal">
            <el-icon><School /></el-icon>
          </div>
          <div class="kpi-info">
            <div class="kpi-label">Lớp dạy trực thuộc</div>
            <div class="kpi-value">{{ stats?.totalClasses || 0 }}</div>
            <div class="kpi-sub">Lớp sinh hoạt của khoa</div>
          </div>
        </div>

        <div class="kpi-card">
          <div class="kpi-icon-wrap bg-blue">
            <el-icon><UserFilled /></el-icon>
          </div>
          <div class="kpi-info">
            <div class="kpi-label">Tổng số sinh viên</div>
            <div class="kpi-value">{{ stats?.totalStudents || 0 }}</div>
            <div class="kpi-sub">Sinh viên trong các lớp</div>
          </div>
        </div>

        <div class="kpi-card">
          <div class="kpi-icon-wrap bg-indigo">
            <el-icon><Avatar /></el-icon>
          </div>
          <div class="kpi-info">
            <div class="kpi-label">Giảng viên phụ trách</div>
            <div class="kpi-value">{{ stats?.totalTeachers || 0 }}</div>
            <div class="kpi-sub">Giảng dạy các học phần</div>
          </div>
        </div>

        <div class="kpi-card" @click="$router.push('/manager/attendance')">
          <div class="kpi-icon-wrap bg-orange">
            <el-icon><Management /></el-icon>
          </div>
          <div class="kpi-info">
            <div class="kpi-label">Lớp học phần</div>
            <div class="kpi-value">{{ stats?.totalCourseSections || 0 }}</div>
            <div class="kpi-sub">Đang mở trong học kỳ</div>
          </div>
        </div>
      </div>

      <!-- Charts Row 1: 2 Pie Charts -->
      <div class="charts-grid-2">
        <div class="chart-box">
          <div class="chart-header">
            <div class="chart-title">Tỷ lệ chuyên cần điểm danh</div>
            <div class="chart-hint">Nhấp vào từng phần biểu đồ để xem chi tiết</div>
          </div>
          <div ref="attChartRef" class="echart-container"></div>
        </div>

        <div class="chart-box">
          <div class="chart-header">
            <div class="chart-title">Tỷ lệ sinh viên cấm thi / đủ ĐK</div>
            <div class="chart-hint">Dựa trên tỷ lệ vắng quy định của học phần</div>
          </div>
          <div ref="banChartRef" class="echart-container"></div>
        </div>
      </div>

      <!-- Charts Row 2: Bar Chart -->
      <div class="chart-box full-width">
        <div class="chart-header">
          <div class="chart-title">Phổ điểm bài thi toàn khoa (Cột)</div>
          <div class="chart-hint">Phân loại theo tiêu chuẩn Giỏi, Khá, Trung bình, Yếu, Kém</div>
        </div>
        <div ref="gradeChartRef" class="echart-container-bar"></div>
      </div>
    </div>

    <!-- Drill-down Dialog on Chart Click -->
    <el-dialog
      v-model="drillDownVisible"
      :title="`Chi tiết phân loại: ${drillDownTitle}`"
      width="650px"
      destroy-on-close
    >
      <div class="drilldown-content">
        <el-alert
          :title="`Dữ liệu chi tiết cho phân khúc: ${drillDownTitle}`"
          type="info"
          :closable="false"
          show-icon
          style="margin-bottom: 16px"
        />
        <el-table :data="drillDownItems" style="width: 100%" size="small" border max-height="400">
          <el-table-column type="index" label="STT" width="55" align="center" />
          <el-table-column prop="studentCode" label="MSSV" width="130" />
          <el-table-column prop="fullName" label="Họ và tên" min-width="180" />
          <el-table-column prop="className" label="Lớp dạy" min-width="140" />
          <el-table-column prop="info" label="Thông tin" min-width="160" />
        </el-table>
      </div>
      <template #footer>
        <el-button @click="drillDownVisible = false">Đóng</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted, onBeforeUnmount, nextTick } from 'vue';
import { ElMessage } from 'element-plus';
import { Refresh, School, UserFilled, Avatar, Management } from '@element-plus/icons-vue';
import * as echarts from 'echarts';
import PageHeader from '@/components/ui/PageHeader.vue';
import {
  managerApi,
  type ManagerDashboardStats,
  type ChartPieSlice,
  type ChartBarData,
} from '@/api/manager';

const loading = ref(false);
const stats = ref<ManagerDashboardStats | null>(null);

// Chart refs
const attChartRef = ref<HTMLElement | null>(null);
const banChartRef = ref<HTMLElement | null>(null);
const gradeChartRef = ref<HTMLElement | null>(null);

let attChart: echarts.ECharts | null = null;
let banChart: echarts.ECharts | null = null;
let gradeChart: echarts.ECharts | null = null;

// Drill-down dialog state
const drillDownVisible = ref(false);
const drillDownTitle = ref('');
const drillDownItems = ref<any[]>([]);

async function loadData() {
  loading.value = true;
  try {
    const [statsRes, attRes, banRes, gradeRes] = await Promise.all([
      managerApi.getDashboard(),
      managerApi.getAttendanceRateChart(),
      managerApi.getBanDistributionChart(),
      managerApi.getGradeDistributionChart(),
    ]);

    stats.value = statsRes.data;
    await nextTick();
    renderAttChart(attRes.data);
    renderBanChart(banRes.data);
    renderGradeChart(gradeRes.data);
  } catch (err: any) {
    ElMessage.error(err.message || 'Không thể tải dữ liệu bảng điều khiển khoa');
  } finally {
    loading.value = false;
  }
}

function renderAttChart(data: ChartPieSlice[]) {
  if (!attChartRef.value) return;
  if (!attChart) {
    attChart = echarts.init(attChartRef.value);
    attChart.on('click', (params: any) => {
      openDrillDown(params.name, 'attendance');
    });
  }

  const seriesData = data.map((d) => ({
    name: d.name,
    value: d.value,
    itemStyle: { color: d.color },
  }));

  attChart.setOption({
    tooltip: { trigger: 'item', formatter: '{b}: {c} lượt ({d}%)' },
    legend: { bottom: 0 },
    series: [
      {
        name: 'Chuyên cần',
        type: 'pie',
        radius: ['45%', '72%'],
        center: ['50%', '45%'],
        avoidLabelOverlap: false,
        itemStyle: { borderRadius: 6, borderColor: '#fff', borderWidth: 2 },
        label: { show: false, position: 'center' },
        emphasis: {
          label: { show: true, fontSize: 16, fontWeight: 'bold' },
        },
        data: seriesData,
      },
    ],
  });
}

function renderBanChart(data: ChartPieSlice[]) {
  if (!banChartRef.value) return;
  if (!banChart) {
    banChart = echarts.init(banChartRef.value);
    banChart.on('click', (params: any) => {
      openDrillDown(params.name, 'bans');
    });
  }

  const seriesData = data.map((d) => ({
    name: d.name,
    value: d.value,
    itemStyle: { color: d.color },
  }));

  banChart.setOption({
    tooltip: { trigger: 'item', formatter: '{b}: {c} SV ({d}%)' },
    legend: { bottom: 0 },
    series: [
      {
        name: 'Tỷ lệ cấm thi',
        type: 'pie',
        radius: '70%',
        center: ['50%', '45%'],
        itemStyle: { borderRadius: 4, borderColor: '#fff', borderWidth: 2 },
        data: seriesData,
      },
    ],
  });
}

function renderGradeChart(data: ChartBarData) {
  if (!gradeChartRef.value) return;
  if (!gradeChart) {
    gradeChart = echarts.init(gradeChartRef.value);
    gradeChart.on('click', (params: any) => {
      openDrillDown(params.name, 'grades');
    });
  }

  gradeChart.setOption({
    tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' } },
    grid: { left: '3%', right: '4%', bottom: '3%', containLabel: true },
    xAxis: {
      type: 'category',
      data: data.categories,
      axisLabel: { fontWeight: 500 },
    },
    yAxis: { type: 'value', minInterval: 1 },
    series: [
      {
        name: 'Số lượng sinh viên',
        type: 'bar',
        barWidth: '45%',
        data: data.series,
        itemStyle: {
          color: new echarts.graphic.LinearGradient(0, 0, 0, 1, [
            { offset: 0, color: '#0284c7' },
            { offset: 1, color: '#0f766e' },
          ]),
          borderRadius: [6, 6, 0, 0],
        },
      },
    ],
  });
}

async function openDrillDown(segmentName: string, type: 'attendance' | 'bans' | 'grades') {
  drillDownTitle.value = segmentName;
  drillDownItems.value = [];
  drillDownVisible.value = true;

  try {
    if (type === 'bans') {
      const res = await managerApi.getBanList();
      const isBanned = segmentName.includes('Cấm');
      drillDownItems.value = res.data
        .filter((s) => (isBanned ? s.banned : !s.banned))
        .map((s) => ({
          studentCode: s.studentCode,
          fullName: s.fullName,
          className: s.className,
          info: isBanned ? (s.banReason || 'Vắng quá số buổi quy định') : `Điểm CC: ${s.attendanceScore}`,
        }));
    } else if (type === 'grades') {
      const res = await managerApi.getExamResults();
      const tier = segmentName.split(' ')[0]; // 'Giỏi', 'Khá', etc.
      drillDownItems.value = res.data
        .filter((s) => s.gradeClassification === tier)
        .map((s) => ({
          studentCode: s.studentCode,
          fullName: s.fullName,
          className: s.className,
          info: `Điểm: ${s.score} — ${s.examTitle}`,
        }));
    } else {
      const res = await managerApi.getBanList();
      drillDownItems.value = res.data.slice(0, 30).map((s) => ({
        studentCode: s.studentCode,
        fullName: s.fullName,
        className: s.className,
        info: `Điểm CC: ${s.attendanceScore}`,
      }));
    }
  } catch (err) {
    console.error('Lỗi khi tải chi tiết drill-down:', err);
  }
}

function handleResize() {
  attChart?.resize();
  banChart?.resize();
  gradeChart?.resize();
}

onMounted(() => {
  loadData();
  window.addEventListener('resize', handleResize);
});

onBeforeUnmount(() => {
  window.removeEventListener('resize', handleResize);
  attChart?.dispose();
  banChart?.dispose();
  gradeChart?.dispose();
});
</script>

<style scoped>
.content-body {
  padding: 24px;
  max-width: var(--content-max);
}

.stats-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 16px;
  margin-bottom: 24px;
}

.kpi-card {
  background: #ffffff;
  padding: 20px;
  border-radius: 8px;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.05);
  display: flex;
  align-items: center;
  gap: 16px;
  cursor: pointer;
  transition: transform 0.2s ease, box-shadow 0.2s ease;

  &:hover {
    transform: translateY(-2px);
    box-shadow: 0 4px 6px -1px rgba(0, 0, 0, 0.1);
  }
}

.kpi-icon-wrap {
  width: 48px;
  height: 48px;
  border-radius: 10px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 24px;
  color: #ffffff;
  flex-shrink: 0;
}

.bg-teal { background: linear-gradient(135deg, #0d9488, #0f766e); }
.bg-blue { background: linear-gradient(135deg, #0284c7, #0369a1); }
.bg-indigo { background: linear-gradient(135deg, #6366f1, #4f46e5); }
.bg-orange { background: linear-gradient(135deg, #f97316, #ea580c); }

.kpi-label {
  font-size: 13px;
  color: #64748b;
  margin-bottom: 4px;
}

.kpi-value {
  font-size: 24px;
  font-weight: 700;
  color: #0f172a;
}

.kpi-sub {
  font-size: 11px;
  color: #94a3b8;
}

.charts-grid-2 {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 20px;
  margin-bottom: 24px;
}

.chart-box {
  background: #ffffff;
  padding: 20px;
  border-radius: 8px;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.05);

  &.full-width {
    grid-column: 1 / -1;
  }
}

.chart-header {
  margin-bottom: 16px;
}

.chart-title {
  font-weight: 600;
  font-size: 15px;
  color: #0f172a;
}

.chart-hint {
  font-size: 12px;
  color: #94a3b8;
  margin-top: 2px;
}

.echart-container {
  height: 280px;
  width: 100%;
}

.echart-container-bar {
  height: 320px;
  width: 100%;
}
</style>
