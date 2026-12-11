Vue.component("menu-list", {
  template: `
    <el-menu :default-active="active" :collapse="isCollapse" :active-text-color="util.theme.menuColor" :background-color="util.theme.menuBGC" text-color="#fff">
      <el-menu-item v-for="(m, i) in menus" :key="i" :index="'' + (i + 1)" @click="route(m.path)" v-if="!m.submenus || !m.submenus.length">
        <i :class="m.icon"></i><span slot="title">{{ m.name }}</span>
      </el-menu-item>
      <el-submenu v-else :index="'' + (i + 1)">
        <template slot="title"><i :class="m.icon"></i><span slot="title">{{ m.name }}</span></template>
        <el-menu-item v-for="(sm, j) in m.submenus" :key="j" :index="i + '-' + (j + 1)" @click="route(m.path + sm.path)">&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;{{ sm.name }}</el-menu-item>
      </el-submenu>
    </el-menu>`,
  data() { return { isCollapse: false, menus: [], active: "1", util }; },
  methods: { route(path) { location.hash = path; } },
  created() {
    const def = [
      { id: 1, name: "控制台总览", icon: "el-icon-data-analysis", path: "/" },
      { id: 2, name: "商品分类管理", icon: "el-icon-folder-opened", path: "/goods/category" },
      { id: 3, name: "商品信息管理", icon: "el-icon-goods", path: "/goods/list" },
      { id: 4, name: "菜单权限管理", icon: "el-icon-menu", path: "/auth/menu" },
      { id: 5, name: "角色分配管理", icon: "el-icon-s-custom", path: "/auth/role" },
      { id: 6, name: "运营用户管理", icon: "el-icon-user", path: "/auth/user" },
      { id: 7, name: "长安学堂档案", icon: "el-icon-reading", path: "/class/student" }
    ];
    const user = util.getUser();
    if (!user || !user.userId) return (this.menus = def);
    axios.get(`/users/${user.userId}/menus`).then(resp => {
      if (!resp || !resp.data || !resp.data.length) return (this.menus = def);
      const map = {};
      resp.data.forEach(m => (map[m.parentId] = map[m.parentId] || []).push(m));
      const top = map[0] || def;
      top.forEach(d => { if (map[d.id]) d.submenus = map[d.id]; });
      this.menus = top;
    }).catch(() => (this.menus = def));
  }
});

Vue.component("banner", {
  template: `
    <div class="banner">
      <div style="display:flex;align-items:center;gap:12px;">
        <el-image class="icon" src="./images/1.png"></el-image>
        <div class="title">坊市 Foro 运营控制台</div>
      </div>
      <div style="display:flex;align-items:center;gap:18px;">
        <el-button size="mini" type="text" style="color:#0d9488;font-weight:500;" onclick="window.open('http://localhost:18080')"><i class="el-icon-shopping-cart-2"></i> 访问商城前台 ↗</el-button>
        <el-dropdown trigger="hover">
          <span style="cursor:pointer;color:#475569;font-size:13px;"><i class="el-icon-menu"></i> 主题配置</span>
          <el-dropdown-menu slot="dropdown">
            <el-dropdown-item style="font-size:12px;display:flex;align-items:center;"><span>菜单底色&nbsp;</span><el-color-picker size="mini" v-model="util.theme.menuBGC"></el-color-picker></el-dropdown-item>
            <el-dropdown-item style="font-size:12px;display:flex;align-items:center;"><span>字体颜色&nbsp;</span><el-color-picker size="mini" v-model="util.theme.menuColor"></el-color-picker></el-dropdown-item>
          </el-dropdown-menu>
        </el-dropdown>
        <el-dropdown @command="logout">
          <span style="cursor:pointer;font-weight:600;color:#0f172a;display:flex;align-items:center;gap:6px;"><i class="el-icon-user-solid" style="color:#0d9488;"></i> {{ user.username || '用户' }}</span>
          <el-dropdown-menu slot="dropdown"><el-dropdown-item command="1">退出登录</el-dropdown-item></el-dropdown-menu>
        </el-dropdown>
      </div>
    </div>`,
  data() { return { util, user: {} }; },
  created() {
    if (!util.isLogin() || !sessionStorage.getItem("token")) return (location.href = "/login.html");
    this.user = util.getUser() || {};
  },
  methods: { logout() { util.logout(); location = "/login.html"; } }
});
