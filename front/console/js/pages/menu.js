const menu = {
  template: ` 
    <el-menu :default-active="active" :collapse="isCollapse" :active-text-color="util.theme.menuColor" :background-color="util.theme.menuBGC" text-color="#fff">
        <el-menu-item :index="'' + (i+1)" v-for="(m,i) in menus" :key="i"  @click="route(m.path, i+1)" v-if="!m.submenus || m.submenus.length == 0">
            <i :class="m.icon"></i>
            <span slot="title">{{m.name}}</span>
        </el-menu-item>
        <el-submenu :index="'' + (i+1)" v-else>
            <template slot="title">
                <i :class="m.icon"></i>
                <span slot="title">{{m.name}}</span>
            </template>  
            <el-menu-item v-for="(sm,j) in m.submenus" :index="i + '-' + (j+1)" :key="j" @click="route(m.path+sm.path, i + '-' + (j+1))">
                &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;{{sm.name}}
            </el-menu-item>
        </el-submenu>
    </el-menu>
    `,
  data() {
    return {
      isCollapse: false,
      menus: [],
      active: "1",
      util,
    }
  },
  methods: {
    route(path, index) {
      location.hash = path;
    }
  },
  created() {
    const defaultMenus = [
      { id: 1, name: "控制台总览", icon: "el-icon-data-analysis", path: "/" },
      { id: 2, name: "商品分类管理", icon: "el-icon-folder-opened", path: "/goods/category" },
      { id: 3, name: "商品信息管理", icon: "el-icon-goods", path: "/goods/list" },
      { id: 4, name: "菜单权限管理", icon: "el-icon-menu", path: "/auth/menu" },
      { id: 5, name: "角色分配管理", icon: "el-icon-s-custom", path: "/auth/role" },
      { id: 6, name: "运营用户管理", icon: "el-icon-user", path: "/auth/user" },
      { id: 7, name: "长安学堂档案", icon: "el-icon-reading", path: "/class/student" }
    ];

    let user = util.getUser();
    if (!user || !user.userId) {
      this.menus = defaultMenus;
      return;
    }

    let userId = user.userId;
    // 1.通过ajax查询当前用户的菜单信息
    axios.get("/users/"+userId+"/menus")
      .then(resp => {
        if (!resp || !resp.data || resp.data.length === 0) {
          this.menus = defaultMenus;
          return;
        }
        let menus = {};
        // 重新组装
        resp.data.forEach(m => {
          if(!menus[m.parentId]){
            menus[m.parentId] = []
          }
          menus[m.parentId].push(m);
        })
        // 找出父菜单
        let data = menus[0] || defaultMenus;
        // 填充子菜单
        data.forEach(d => {
          if (menus[d.id]) {
            d.submenus = menus[d.id];
          }
        })
        // 赋值
        this.menus = data;
      })
      .catch(err => {
        console.log("加载动态菜单异常，启用演示默认菜单", err);
        this.menus = defaultMenus;
      })
  }
}
// 注册菜单组件
Vue.component("menu-list", menu);