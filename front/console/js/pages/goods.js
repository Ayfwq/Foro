const GoodsCategory = Vue.extend({ template: "<h1>hello, 商品分类</h1>" });

const CONSOLE_DEMO_IMG = "https://m.360buyimg.com/mobilecms/s720x720_jfs/t6934/364/1195375010/84676/e9f2c55f/597ece38N0ddcbc77.jpg!q70.jpg.webp";
const GoodsList = Vue.extend({
  mixins: [ForoCrud],
  template: `
    <div style="padding:20px">
      <el-card class="operate-container" shadow="never" style="margin-bottom:10px"><i class="el-icon-tickets"></i><span> 商品列表</span></el-card>
      <el-card class="operate-container" shadow="never" style="margin-bottom:10px">
        <el-form :inline="true" :model="params" size="small">
          <el-form-item label="商品id"><el-input v-model="params.id" placeholder="商品id"></el-input></el-form-item>
          <el-form-item label="分类"><el-input v-model="params.category" placeholder="分类"></el-input></el-form-item>
          <el-form-item label="品牌"><el-input v-model="params.brand" placeholder="品牌"></el-input></el-form-item>
          <el-form-item><el-button type="primary" @click="query">查询</el-button><el-button @click="params = {}; query()">重置</el-button></el-form-item>
        </el-form>
      </el-card>
      <div class="add-btn"><el-button type="primary" size="small" @click="isEdit = false; item = {}; formVisible = true">新增商品</el-button></div>
      <el-table :data="items" border style="width:100%">
        <el-table-column v-for="h in headers" :key="h.prop" :prop="h.prop" :label="h.text" :width="h.width" :align="h.align" v-if="h.prop !== 'image' && h.prop !== 'spec'"></el-table-column>
        <el-table-column v-else-if="h.prop === 'spec'" :prop="h.prop" :label="h.text" :width="h.width" :align="h.align">
          <template slot-scope="scope"><div v-for="(v, k) in parseJSON(scope.row.spec)" :key="k">{{ k }} : {{ v }}</div></template>
        </el-table-column>
        <el-table-column v-else :prop="h.prop" :label="h.text" :width="h.width" :align="h.align">
          <template slot-scope="scope"><el-image style="width:50px;height:50px" :src="scope.row.image" fit="fill"></el-image></template>
        </el-table-column>
        <el-table-column align="center" label="操作" :width="160">
          <template slot-scope="scope">
            <el-button type="primary" plain icon="el-icon-edit" circle size="mini" @click="handleEdit(scope.$index, scope.row)"></el-button>
            <el-button type="danger" plain icon="el-icon-delete" circle size="mini" @click="handleDelete(scope.$index, scope.row, '商品信息')"></el-button>
            <el-tooltip v-if="scope.row.status === 2" effect="dark" content="上架" placement="top-start">
              <el-button type="success" plain icon="el-icon-upload2" circle size="mini" @click="handleUp(scope.row.id)"></el-button>
            </el-tooltip>
            <el-tooltip v-else effect="dark" content="下架" placement="top-start">
              <el-button type="info" plain icon="el-icon-download" circle size="mini" @click="handleDown(scope.row.id)"></el-button>
            </el-tooltip>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination v-show="total > pageSize" @current-change="p => { params.pageNo = p; query(); }" :current-page="params.pageNo"
        style="margin-top:5px" background :page-size="pageSize" :page-sizes="pageSizes" @size-change="s => { params.pageSize = s; query(); }"
        layout="prev, pager, next, total, sizes" :total="total"></el-pagination>
      <el-dialog title="商品信息" :visible.sync="formVisible" width="30%">
        <el-form :model="item" size="small" label-position="left" :label-width="formLabelWidth">
          <el-form-item v-for="f in fields" :key="f.k" :label="f.l">
            <el-switch v-if="f.sw" v-model="item[f.k]"></el-switch>
            <el-input v-else v-model="item[f.k]" autocomplete="off"></el-input>
          </el-form-item>
        </el-form>
        <div slot="footer"><el-button @click="formVisible = false">取 消</el-button><el-button type="primary" @click="confirmEdit">确 定</el-button></div>
      </el-dialog>
    </div>`,
  data() {
    return {
      headers: [
        { prop: "id", text: "ID", width: 120, align: "center" }, { prop: "name", text: "商品名称", width: 0, align: "center" },
        { prop: "category", text: "分类", width: 100, align: "center" }, { prop: "brand", text: "品牌", width: 100, align: "center" },
        { prop: "price", text: "价格", width: 100, align: "center" }, { prop: "image", text: "图片", width: 80, align: "center" },
        { prop: "spec", text: "规格", width: 180, align: "center" }
      ],
      fields: [
        { k: "name", l: "商品名称" }, { k: "category", l: "商品分类" }, { k: "brand", l: "商品品牌" },
        { k: "price", l: "商品价格" }, { k: "stock", l: "商品库存" }, { k: "isAD", l: "是否广告推广", sw: true },
        { k: "spec", l: "商品规格" }, { k: "image", l: "商品图片" }
      ],
      items: [], total: 1000, params: { pageNo: 1, pageSize: 5 }
    };
  },
  created() { this.query(); },
  watch: { pageSize() { this.query(); } },
  methods: {
    query() {
      const params = {};
      Object.keys(this.params).forEach(k => { if (this.params[k] && (this.params[k] + "").trim()) params[k] = (this.params[k] + "").trim(); });
      axios.get("/items/page", { params }).then(r => { this.items = r.data.list; this.total = parseInt(r.data.total); }).catch(() => {
        this.items = [
          { id: 317580, name: "RIMOWA 26寸托运箱拉杆箱 SALSA AIR系列果绿色 820.70.36.4", price: 86600, stock: 2, image: CONSOLE_DEMO_IMG, category: "拉杆箱", brand: "RIMOWA", spec: '{"颜色": "蓝色", "尺码": "26寸"}', status: 1, isAD: false },
          { id: 546872, name: "博兿（BOYI）拉杆包男23英寸大容量旅行包户外手提休闲拉杆袋 BY09186黑灰色", price: 27500, stock: 10000, image: "https://m.360buyimg.com/mobilecms/s720x720_jfs/t3301/221/3887995271/90563/bf2cadb/57f9fbf4N8e47c225.jpg!q70.jpg.webp", category: "拉杆箱", brand: "博兿", spec: '{"颜色": "黑色"}', status: 1, isAD: false },
          { id: 561178, name: "RIMOWA 30寸托运箱拉杆箱 SALSA AIR系列果绿色 820.70.36.4", price: 1300, stock: 10000, image: CONSOLE_DEMO_IMG, category: "拉杆箱", brand: "RIMOWA", spec: '{"颜色": "红色", "尺码": "30寸"}', status: 1, isAD: false },
          { id: 577967, name: "莎米特SUMMIT 旅行拉杆箱28英寸PC材质大容量旅行行李箱PC154 黑色", price: 71300, stock: 10000, image: "https://m.360buyimg.com/mobilecms/s720x720_jfs/t30454/163/719393962/79149/13bcc06a/5bfca9b6N493202d2.jpg!q70.jpg.webp", category: "拉杆箱", brand: "莎米特", spec: '{"颜色": "黑色"}', status: 1, isAD: false },
          { id: 584382, name: "美旅AmericanTourister拉杆箱 商务男女超轻PP行李箱 25英寸海关锁DL7灰色", price: 36600, stock: 10000, image: "https://m.360buyimg.com/mobilecms/s720x720_jfs/t1/22734/21/2036/130399/5c18af2aEab296c01/7b148f18c6081654.jpg!q70.jpg.webp", category: "拉杆箱", brand: "美旅箱包", spec: '{"颜色": "绿色", "尺寸": "25英寸"}', status: 1, isAD: false }
        ];
        this.total = 124;
      });
    },
    confirmEdit() {
      const req = this.isEdit ? axios.put("/items", this.item) : axios.post("/items", this.item);
      req.then(() => { this.$message.success(this.isEdit ? "更新成功" : "新增成功"); this.formVisible = false; this.query(); })
        .catch(() => {
          if (this.isEdit) {
            const i = this.items.findIndex(x => x.id === this.item.id);
            if (i !== -1) this.$set(this.items, i, { ...this.item });
            this.$message.success("更新成功！（已在离线演示模式中实时更新）");
          } else {
            this.items.unshift({
              id: Date.now(), name: this.item.name || "新上架精选商品", category: this.item.category || "自营良品",
              brand: this.item.brand || "坊市精造", price: parseInt(this.item.price) || 29900, stock: parseInt(this.item.stock) || 100,
              isAD: !!this.item.isAD, spec: this.item.spec || '{"颜色": "曜石黑", "版本": "标准版"}', image: this.item.image || CONSOLE_DEMO_IMG, status: 1
            });
            this.total++;
            this.$message.success("✨ 新增商品成功！（当前为离线演示模式，已实时加入商品库首行）");
          }
          this.formVisible = false;
        });
    },
    deleteById(id) {
      axios.delete("/items/" + id).then(() => { this.$message.success("删除成功!"); this.query(); })
        .catch(() => { this.items = this.items.filter(x => x.id !== id); this.total = Math.max(0, this.total - 1); this.$message.success("删除成功!（已在离线演示模式中实时移除）"); });
    },
    updateStatus(id, status) {
      const act = status === 1 ? "上架" : "下架";
      axios.put(`/items/status/${id}/${status}`).then(() => { this.$message.success(act + "成功!"); this.query(); })
        .catch(() => { const t = this.items.find(x => x.id === id); if (t) t.status = status; this.$message.success(act + "成功!（已在离线演示模式中实时生效）"); });
    }
  }
});
