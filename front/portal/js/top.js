const topApp = {
  template: `
  <div class="f-topbar">
    <div class="f-wrap">
      <ul class="f-links">
        <li><span class="f-top-badge">坊市 FORO</span></li>
        <li v-if="!user"><a href="/login.html">请登录</a></li>
        <li v-if="!user"><a href="/login.html?mode=register">免费注册</a></li>
        <li v-else>欢迎您&nbsp;<b class="f-user">{{ user.username }}</b></li>
        <li v-if="user"><a href="#" @click.prevent="util.logout()">退出登录</a></li>
      </ul>
      <ul class="f-links">
        <li><a href="/orders.html">我的订单</a></li>
        <li><a href="/cart.html">我的购物车</a></li>
        <li><a href="/seckill.html">限时秒杀</a></li>
        <li><a href="/search.html">全部商品</a></li>
        <li><a href="http://localhost:18082" target="_blank">运营控制台 ↗</a></li>
        <li><a href="http://localhost:18081/items.html" target="_blank">商品管理 ↗</a></li>
      </ul>
    </div>
  </div>
  `,
  data() {
    return {
      user: null,
      util
    }
  },
  mounted() {
    this.user = this.util.store.get("user-info")
  }
}

Vue.component("top", topApp);
