const banner = {
  template: `
    <div class="banner">
        <div style="display: flex; align-items: center; gap: 12px;">
            <el-image class="icon" src="./images/1.png"></el-image>
            <div class="title">坊市 Foro 运营控制台</div>
        </div>
        <div style="display: flex; align-items: center; gap: 18px;">
            <el-button size="mini" type="text" style="color: #0d9488; font-weight: 500;" onclick="window.open('http://localhost:18080')">
                <i class="el-icon-shopping-cart-2"></i> 访问商城前台 ↗
            </el-button>
            <el-dropdown trigger="hover">
                <span class="el-dropdown-link" style="cursor: pointer; color: #475569; font-size: 13px;">
                    <i class="el-icon-menu"></i> 主题配置
                </span>
                <el-dropdown-menu slot="dropdown">
                    <el-dropdown-item style="font-size: 12px; line-height: 16px; display: flex; align-items: center;">
                    <span>菜单底色&nbsp;</span><el-color-picker size="mini" v-model="util.theme.menuBGC"></el-color-picker>
                    </el-dropdown-item>
                    <el-dropdown-item style="font-size: 12px; line-height: 16px; display: flex; align-items: center;">
                    <span>字体颜色&nbsp;</span><el-color-picker size="mini" v-model="util.theme.menuColor"></el-color-picker>
                    </el-dropdown-item>
                </el-dropdown-menu>
            </el-dropdown>
            <el-dropdown @command="handleCommand">
              <span class="el-dropdown-link" style="cursor: pointer; font-weight: 600; color: #0f172a; display: flex; align-items: center; gap: 6px;">
                  <i class="el-icon-user-solid" style="color: #0d9488;"></i> {{user.username || '用户'}}
              </span>
              <el-dropdown-menu slot="dropdown">
                  <el-dropdown-item command="1">退出登录</el-dropdown-item>
              </el-dropdown-menu>
            </el-dropdown>
        </div>
    </div>
    `,
  data() {
    return {
      util,
      user: {}
    }
  },
  created() {
    if (!util.isLogin() || !sessionStorage.getItem("token")) {
      location.href = "/login.html";
      return;
    }
    this.user = util.store.get("user-info") || {};
  },
  methods: {
    handleCommand(i) {
      this.logout();
    },
    logout(){
      util.logout();
      location = "/login.html";
    }
  }
}

// 注册 banner 组件
Vue.component("banner", banner);
