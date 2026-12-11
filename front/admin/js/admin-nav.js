Vue.component("admin-nav", {
  props: { active: String, domain: String },
  template: `
  <nav class="admin-navbar">
    <div class="admin-nav-wrap">
      <div class="admin-nav-brand">
        <img class="admin-nav-logo" src="/shared/img/app_icon.png" alt="坊市 Foro">
        <span class="admin-nav-title">坊市 Foro 数据管理后台</span>
        <span class="admin-nav-tag">{{ domain }}</span>
      </div>
      <div class="admin-nav-links">
        <a class="admin-nav-link" :class="{ 'is-active': active === 'items' }" href="./items.html">商品管理</a>
        <a class="admin-nav-link" :class="{ 'is-active': active === 'users' }" href="./users.html">用户管理</a>
        <a class="admin-nav-link" href="http://localhost:18080" target="_blank">🛒 商城前台 ↗</a>
        <a class="admin-nav-link" href="http://localhost:18082" target="_blank">📊 运营控制台 ↗</a>
      </div>
    </div>
  </nav>`
});
