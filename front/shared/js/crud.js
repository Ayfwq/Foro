// 后台通用数据表与离线演示兜底混入
const ForoCrud = {
  data() {
    return {
      pageSize: 5,
      pageSizes: [5, 10, 20, 50, 100, 200],
      total: 0,
      formVisible: false,
      formLabelWidth: "100px",
      item: { isAD: false, image: "" },
      isEdit: false
    };
  },
  methods: {
    parseJSON(str) { return str ? JSON.parse(str) : {}; },
    handleEdit(idx, row) {
      if (row.status === 1) {
        return this.$message.error("上架的记录不能修改，请先下架！");
      }
      this.isEdit = true;
      this.item = JSON.parse(JSON.stringify(row));
      this.formVisible = true;
    },
    handleDelete(idx, row, label = "信息") {
      if (row.status === 1) {
        return this.$message.error("上架的记录不能删除，请先下架！");
      }
      this.$confirm(`此操作将永久删除${label}, 是否继续?`, "提示", {
        confirmButtonText: "确定", cancelButtonText: "取消", type: "warning"
      }).then(() => this.deleteById(row.id))
        .catch(() => this.$message.info("已取消删除"));
    },
    handleUp(id) { this.updateStatus(id, 1); },
    handleDown(id) { this.updateStatus(id, 2); }
  }
};
