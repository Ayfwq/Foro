const options = {
  title: { text: "订单统计" },
  tooltip: { trigger: "axis", axisPointer: { type: "cross", label: { backgroundColor: "#6a7985" } } },
  legend: { data: ["订单数量", "订单金额"] },
  toolbox: { feature: { saveAsImage: {} } },
  grid: { left: "3%", right: "4%", bottom: "3%", containLabel: true },
  xAxis: [{ type: "category", boundaryGap: false, data: ["2021-11-01", "2021-11-02", "2021-11-03", "2021-11-04", "2021-11-05", "2021-11-06", "2021-11-07", "2021-11-08", "2021-11-09"] }],
  yAxis: [{ type: "value" }, { type: "value" }],
  series: [
    { name: "订单数量", type: "line", stack: "Total", areaStyle: {}, emphasis: { focus: "series" }, data: [10, 20, 33, 50, 80, 60, 20, 60, 50] },
    { name: "订单金额", type: "line", stack: "Total", areaStyle: {}, emphasis: { focus: "series" }, data: [1093, 2230, 3623, 6423, 8492, 6293, 2293, 4293, 8293] }
  ]
};

const Index = Vue.extend({
  template: `
    <div class="app-container">
      <div class="overview-layout">
        <el-row :gutter="20">
          <el-col :span="12" v-for="card in overviews" :key="card.title">
            <div class="out-border">
              <div class="layout-title">{{ card.title }}</div>
              <div style="padding:40px">
                <el-row><el-col :span="6" class="overview-item-value" v-for="m in card.items" :key="m.l">{{ m.v }}</el-col></el-row>
                <el-row><el-col :span="6" class="overview-item-title" v-for="m in card.items" :key="m.l">{{ m.l }}</el-col></el-row>
              </div>
            </div>
          </el-col>
        </el-row>
      </div>
      <div class="statistics-layout">
        <div class="layout-title">订单统计</div>
        <el-row>
          <el-col :span="4">
            <div style="padding:20px">
              <div v-for="(s, idx) in stats" :key="s.t" :style="{ marginTop: idx ? '20px' : '0' }">
                <div style="color:#909399;font-size:14px">{{ s.t }}</div>
                <div style="color:#606266;font-size:24px;padding:10px 0">{{ s.v }}</div>
                <div><span :class="s.cls" style="font-size:14px">{{ s.d }}</span> <span style="color:#C0C4CC;font-size:14px">{{ s.c }}</span></div>
              </div>
            </div>
          </el-col>
          <el-col :span="20">
            <div style="padding:10px;border-left:1px solid #DCDFE6;">
              <el-date-picker style="float:right;z-index:1" size="small" v-model="orderCountDate" type="daterange" align="right"
                unlink-panels range-separator="至" start-placeholder="开始日期" end-placeholder="结束日期"
                @change="getData" :picker-options="pickerOptions"></el-date-picker>
              <div id="eline" style="width:90%;height:380px;margin-top:35px"></div>
            </div>
          </el-col>
        </el-row>
      </div>
    </div>`,
  data() {
    const shortcut = (text, days) => ({
      text,
      onClick(picker) {
        const s = new Date(2018, 10, 1);
        picker.$emit("pick", [s, new Date(s.getTime() + 86400000 * days)]);
      }
    });
    return {
      overviews: [
        { title: "商品总览", items: [{ v: 100, l: "已下架" }, { v: 400, l: "已上架" }, { v: 50, l: "库存紧张" }, { v: 500, l: "全部商品" }] },
        { title: "用户总览", items: [{ v: 100, l: "今日新增" }, { v: 200, l: "昨日新增" }, { v: 1000, l: "本月新增" }, { v: 5000, l: "会员总数" }] }
      ],
      stats: [
        { t: "本月订单总数", v: 10000, d: "+10%", cls: "color-success", c: "同比上月" },
        { t: "本周订单总数", v: 1000, d: "-10%", cls: "color-danger", c: "同比上周" },
        { t: "本月销售总额", v: 100000, d: "+10%", cls: "color-success", c: "同比上月" },
        { t: "本周销售总额", v: 50000, d: "-10%", cls: "color-danger", c: "同比上周" }
      ],
      pickerOptions: { shortcuts: [shortcut("最近一周", 7), shortcut("最近一月", 30)] },
      orderCountDate: [new Date(2021, 10, 1), new Date(2021, 10, 8)]
    };
  },
  mounted() { this.getData(); },
  methods: { getData() { echarts.init(document.getElementById("eline")).setOption(options); } }
});
