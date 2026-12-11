Vue.component("top", {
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
        <li><a href="/cart.html">我的购物车</a></li>
        <li><a href="/search.html">全部商品</a></li>
        <li><a href="http://localhost:18082" target="_blank">运营控制台 ↗</a></li>
        <li><a href="http://localhost:18081/items.html" target="_blank">商品管理 ↗</a></li>
      </ul>
    </div>
  </div>`,
  data() { return { user: null, util }; },
  mounted() { this.user = util.store.get("user-info"); }
});

Vue.component("portal-footer", {
  template: `
  <footer class="f-footer">
    <div class="f-wrap">
      <span>坊市 Foro · 唐长安西市</span>
      <span>本页面为课程演示项目</span>
    </div>
  </footer>`
});

Vue.component("checkout-header", {
  props: { title: String, step: Number },
  template: `
  <header class="c-head">
    <div class="f-wrap">
      <a class="f-logo" href="/"><img src="/shared/img/logo.svg" alt="坊市 Foro"></a>
      <span class="c-head-title">{{ title }}</span>
      <div class="c-steps">
        <span class="c-step" :class="{ 'is-on': step === 1 }"><i>1</i>确认订单</span>
        <span class="c-step" :class="{ 'is-on': step === 2 }"><i>2</i>付款</span>
        <span class="c-step" :class="{ 'is-on': step === 3 }"><i>3</i>完成</span>
      </div>
    </div>
  </header>`
});
