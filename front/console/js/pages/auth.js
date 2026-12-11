const AuthMenu = Vue.extend({
  template: `
    <div style="padding:20px">
      <el-card class="operate-container" shadow="never" style="margin-bottom:10px">
        <i class="el-icon-tickets"></i><span> 菜单列表</span>
        <el-button size="mini" class="btn-add" @click="handleAdd()" style="margin-left:20px">添加菜单</el-button>
      </el-card>
      <el-table header-align="center" :data="tableData" style="width:100%" row-key="id" border lazy :load="load" :tree-props="{children:'submenus',hasChildren:'hasChildren'}">
        <el-table-column prop="id" label="编号" width="250"></el-table-column>
        <el-table-column align="center" prop="name" label="名称" width="250"></el-table-column>
        <el-table-column align="center" prop="path" label="路径" width="250"></el-table-column>
        <el-table-column align="center" prop="icon" label="图标" width="250">
          <template slot-scope="scope"><i :class="scope.row.icon"></i><span style="margin-left:10px">{{ scope.row.icon }}</span></template>
        </el-table-column>
        <el-table-column label="操作">
          <template slot-scope="scope">
            <el-button size="mini" type="success" plain @click="handleEdit(scope.row)">编辑</el-button>
            <el-button plain size="mini" type="danger" @click="handleDelete(scope.row)">删除</el-button>
            <el-button plain v-if="scope.row.parentId === 0" size="mini" type="primary" @click="handleAdd(scope.row)">新增</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-dialog title="菜单信息" :visible.sync="formVisible" width="30%">
        <el-form :model="item" size="small" label-position="left" label-width="100px">
          <el-form-item label="菜单名称"><el-input v-model="item.name"></el-input></el-form-item>
          <el-form-item label="菜单路径"><el-input v-model="item.path"></el-input></el-form-item>
          <el-form-item label="菜单图标" v-show="hasIcon"><el-input v-model="item.icon"></el-input></el-form-item>
        </el-form>
        <div slot="footer"><el-button @click="formVisible = false">取 消</el-button><el-button type="primary" @click="confirmForm">确 定</el-button></div>
      </el-dialog>
    </div>`,
  data() { return { tableData: [], item: { hasChildren: false, parentId: 0 }, formVisible: false, isEdit: false, hasIcon: true }; },
  created() { axios.get("/menus/of/parent/0").then(r => (this.tableData = r.data)).catch(() => this.$message.error("查询失败")); },
  methods: {
    load(tree, node, resolve) { axios.get("/menus/of/parent/" + tree.id).then(r => resolve(r.data)).catch(console.log); },
    handleEdit(r) { this.hasIcon = r.parentId === 0; this.isEdit = true; this.item = JSON.parse(JSON.stringify(r)); this.formVisible = true; },
    handleAdd(r) { this.isEdit = false; this.item = { hasChildren: false, parentId: r ? r.id : 0 }; this.hasIcon = !r; this.formVisible = true; },
    handleDelete(r) {
      this.$confirm("此操作将永久删除菜单及下级菜单, 是否继续?", "提示", { type: "warning" }).then(() => {
        axios.delete("/menus/" + r.id).then(() => { this.$message.success("删除成功!"); util.reload(this, r.parentId === 0); })
          .catch(() => this.$message.error("删除失败!"));
      }).catch(() => this.$message.info("已取消删除"));
    },
    confirmForm() {
      const req = this.isEdit ? axios.put("/menus", this.item) : axios.post("/menus", this.item);
      req.then(() => {
        this.$message.success(this.isEdit ? "更新成功" : "新增成功");
        this.formVisible = false;
        util.reload(this, !this.isEdit && this.item.parentId === 0);
      }).catch(() => this.$message.error(this.isEdit ? "更新失败" : "新增失败"));
    }
  }
});

const AuthRole = Vue.extend({
  template: `
    <div style="padding:20px">
      <el-card class="operate-container" shadow="never" style="margin-bottom:10px">
        <i class="el-icon-tickets"></i><span> 角色列表</span>
        <el-button size="mini" class="btn-add" @click="isEdit = false; item = {}; formVisible = true" style="margin-left:20px">添加角色</el-button>
      </el-card>
      <el-table :data="tableData" style="width:100%" row-key="id" border header-align="center">
        <el-table-column align="center" prop="id" label="编号" width="280"></el-table-column>
        <el-table-column align="center" prop="name" label="名称" width="280"></el-table-column>
        <el-table-column align="center" prop="label" label="描述" width="280"></el-table-column>
        <el-table-column align="center" label="操作">
          <template slot-scope="scope">
            <el-button size="mini" type="success" plain @click="isEdit = true; item = JSON.parse(JSON.stringify(scope.row)); formVisible = true">编辑</el-button>
            <el-button plain size="mini" type="danger" @click="handleDelete(scope.row)">删除</el-button>
            <el-button plain size="mini" type="primary" @click="handleMenuAuth(scope.row)">管理菜单权限</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-dialog title="角色信息" :visible.sync="formVisible" width="30%">
        <el-form :model="item" size="small" label-position="left" label-width="100px">
          <el-form-item label="角色名称"><el-input v-model="item.name"></el-input></el-form-item>
          <el-form-item label="角色描述"><el-input v-model="item.description"></el-input></el-form-item>
        </el-form>
        <div slot="footer"><el-button @click="formVisible = false">取 消</el-button><el-button type="primary" @click="confirmForm">确 定</el-button></div>
      </el-dialog>
      <el-dialog title="角色菜单权限信息" :visible.sync="showMenuAuth" width="30%">
        <el-tree ref="tree" :data="menuData" show-checkbox node-key="id" :default-expanded-keys="level1Menus" :default-checked-keys="level2Menus" :props="{children:'submenus',label:'name'}"></el-tree>
        <div slot="footer"><el-button @click="showMenuAuth = false">取 消</el-button><el-button type="primary" @click="confirmMenuAuth">确 定</el-button></div>
      </el-dialog>
    </div>`,
  data() { return { tableData: [], item: {}, formVisible: false, showMenuAuth: false, isEdit: false, menuData: [], level1Menus: [], level2Menus: [], currentRoleId: 0 }; },
  created() { axios.get("/roles/all").then(r => (this.tableData = r.data)).catch(() => this.$message.error("查询失败")); },
  methods: {
    handleDelete(r) {
      this.$confirm("此操作将永久角色, 是否继续?", "提示", { type: "warning" }).then(() => {
        axios.delete("/roles/" + r.id).then(() => { this.$message.success("删除成功!"); util.reload(this); })
          .catch(() => this.$message.error("删除失败!"));
      }).catch(() => this.$message.info("已取消删除"));
    },
    confirmForm() {
      const req = this.isEdit ? axios.put("/role", this.item) : axios.post("/role", this.item);
      req.then(() => { this.$message.success(this.isEdit ? "更新成功" : "新增成功"); this.formVisible = false; util.reload(this); })
        .catch(() => this.$message.error(this.isEdit ? "更新失败" : "新增失败"));
    },
    handleMenuAuth(r) {
      this.currentRoleId = r.id;
      axios.get("/menus/all").then(resp => {
        const map = {};
        resp.data.forEach(m => (map[m.parentId] = map[m.parentId] || []).push(m));
        const data = map[0] || [];
        data.forEach(d => { d.submenus = map[d.id]; this.level1Menus.push(d.id); });
        this.menuData = data;
        return axios.get(`/roles/${r.id}/menus`);
      }).then(rp => {
        const l2 = rp.data.filter(m => m.parentId !== 0 || !m.hasChildren).map(m => m.id);
        this.showMenuAuth = true;
        this.$nextTick(() => this.$refs.tree.setCheckedKeys(l2));
      }).catch(() => this.$message.error("查询失败"));
    },
    confirmMenuAuth() {
      axios.put("/roles/menus", { id: this.currentRoleId, menuIds: this.$refs.tree.getCheckedKeys() })
        .then(() => { this.showMenuAuth = false; this.$message.success("更新权限成功"); })
        .catch(() => this.$message.error("更新权限失败"));
    }
  }
});

const AuthUser = Vue.extend({
  template: `
    <div style="padding:20px">
      <el-card class="operate-container" shadow="never" style="margin-bottom:10px"><i class="el-icon-tickets"></i><span> 用户列表</span></el-card><br>
      <el-form :inline="true" :model="params" size="small">
        <el-form-item label="用户名"><el-input v-model="params.name" placeholder="用户名"></el-input></el-form-item>
        <el-form-item label="手机号"><el-input v-model="params.phone" placeholder="手机号"></el-input></el-form-item>
        <el-form-item label="状态">
          <el-select v-model="params.status" placeholder="状态">
            <el-option v-for="(l, v) in {'':'全部','1':'正常','2':'冻结','3':'失败锁定'}" :key="v" :label="l" :value="v"></el-option>
          </el-select>
        </el-form-item>
        <el-form-item label="异常状态">
          <el-select v-model="params.riskStatus" placeholder="状态">
            <el-option v-for="(l, v) in {'':'全部','1':'无异常','2':'重试密码','3':'异地登录'}" :key="v" :label="l" :value="v"></el-option>
          </el-select>
        </el-form-item>
        <el-form-item><el-button type="primary" @click="search">查询</el-button><el-button @click="resetForm">重置</el-button></el-form-item>
      </el-form>
      <el-table header-align="center" :data="tableData" style="width:100%;margin-top:10px" row-key="id" border>
        <el-table-column align="center" prop="id" label="编号" width="100"></el-table-column>
        <el-table-column align="center" prop="username" label="用户名" width="100"></el-table-column>
        <el-table-column align="center" prop="phone" label="手机号" width="120"></el-table-column>
        <el-table-column align="center" prop="role" label="角色" width="100"></el-table-column>
        <el-table-column align="center" prop="failureTimes" label="登录失败次数" width="120"></el-table-column>
        <el-table-column align="center" prop="latestLoginTime" label="最近登录时间" width="180"></el-table-column>
        <el-table-column align="center" prop="riskStatus" label="风险情况" width="120"><template slot-scope="scope">{{ riskStatusMap[scope.row.riskStatus] }}</template></el-table-column>
        <el-table-column align="center" prop="status" label="状态" width="90"><template slot-scope="scope">{{ statusMap[scope.row.status] }}</template></el-table-column>
        <el-table-column align="center" label="操作">
          <template slot-scope="scope">
            <el-button size="mini" type="primary" plain @click="handleRoleAuth(scope.row.id)">角色</el-button>
            <el-button plain v-if="scope.row.status === 1" size="mini" type="danger" @click="updateUserState(scope.row.id, 2)">冻结</el-button>
            <el-button plain v-if="scope.row.status === 1" size="mini" type="warning" @click="handleLock(scope.row.id)">锁定</el-button>
            <el-button plain v-if="scope.row.status !== 1" size="mini" type="success" @click="updateUserState(scope.row.id, 1)">恢复</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div style="display:flex;margin-top:10px">
        <el-pagination background layout="prev, pager, next" @current-change="p => { params.pageNo = p; search(); }" :page-size="params.pageSize" :total="total"></el-pagination>
      </div>
      <el-dialog title="用户角色信息" :visible.sync="formVisible" width="30%">
        <el-select v-model="roleIds" multiple placeholder="请选择"><el-option v-for="item in roles" :key="item.id" :label="item.label" :value="item.id"></el-option></el-select>
        <div slot="footer"><el-button @click="formVisible = false">取 消</el-button><el-button type="primary" @click="confirmForm">确 定</el-button></div>
      </el-dialog>
    </div>`,
  data() {
    return {
      tableData: [], total: 0, roleIds: [], userId: 0, roles: [], formVisible: false,
      params: { pageNo: 1, pageSize: 5, name: "", phone: "", status: "", riskStatus: "", bTime: "", eTime: "" },
      statusMap: ["", "正常", "冻结", "锁定"], riskStatusMap: ["", "无风险", "密码重试", "异地登录"]
    };
  },
  created() {
    this.search();
    axios.get("/roles/all").then(r => (this.roles = r.data)).catch(() => this.$message.error("查询角色失败"));
  },
  methods: {
    resetForm() { this.params = { pageNo: 1, pageSize: 5, name: "", phone: "", status: "" }; this.search(); },
    handleLock(id) {
      this.$confirm("请选择锁定时长", "提示", { confirmButtonText: "10分钟", cancelButtonText: "60分钟", type: "warning" })
        .then(() => this.updateUserState(id, 3, 10)).catch(() => this.updateUserState(id, 3, 60));
    },
    updateUserState(id, state, lockMinutes) {
      const msg = this.statusMap[state];
      axios.put("/users/state", { id, state, lockMinutes })
        .then(() => this.$message.success(msg + "成功!"))
        .catch(() => this.$message.error(msg + "失败!"));
    },
    search() {
      const params = {};
      Object.keys(this.params).forEach(k => { if (this.params[k]) params[k] = this.params[k]; });
      axios.get("/users/page", { params }).then(resp => {
        resp.data.list.forEach(u => (u.enable = `${u.id}/${u.enable}`));
        this.tableData = resp.data.list;
        this.total = parseInt(resp.data.total);
      }).catch(() => {
        this.$message.error("查询失败，展示临时数据");
        this.tableData = [
          { id: 317581, username: "Jack", phone: "13688990912", role: "用户", status: 2, riskStatus: 3, failureTimes: 3, latestLoginTime: "2019-04-30 21:10:10" },
          { id: 3175802, username: "Rose", phone: "13688990912", role: "用户", status: 3, riskStatus: 2, failureTimes: 5, latestLoginTime: "2019-04-30 21:10:10" },
          { id: 317583, username: "Hope", phone: "13688990913", role: "管理员", status: 1, riskStatus: 1, failureTimes: 0, latestLoginTime: "2019-05-30 12:20:10" }
        ];
        this.total = 20;
      });
    },
    handleRoleAuth(id) {
      this.userId = id;
      axios.get(`/users/${id}/roles`).then(r => { this.roleIds = r.data; this.formVisible = true; })
        .catch(() => this.$message.error("查询用户角色失败"));
    },
    confirmForm() {
      axios.put("/users/role", { id: this.userId, roleIds: this.roleIds })
        .then(() => { this.formVisible = false; this.$message.success("更新角色成功"); })
        .catch(() => this.$message.error("更新角色失败"));
    }
  }
});
