const ClassStudent = Vue.extend({
  template: `
    <div>
      <el-table :data="tableData" style="width:100%">
        <el-table-column prop="date" label="日期" width="180"></el-table-column>
        <el-table-column prop="name" label="姓名" width="180"></el-table-column>
        <el-table-column prop="address" label="地址"></el-table-column>
      </el-table>
    </div>`,
  data() {
    return {
      tableData: ["02|1518", "04|1517", "01|1519", "03|1516"].map(s => {
        const [d, n] = s.split("|");
        return { date: `2016-05-${d}`, name: "王小虎", address: `上海市普陀区金沙江路 ${n} 弄` };
      })
    };
  }
});
