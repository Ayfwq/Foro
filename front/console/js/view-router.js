class ViewRouter {
  static install() {}
  constructor(options) {
    this.routeMap = Object.fromEntries(options.routes.map(r => [r.path, r]));
    this.app = new Vue({ data: { curr: "/" } });
    const update = () => (this.app.curr = location.hash.slice(1) || "/");
    window.addEventListener("load", update);
    window.addEventListener("hashchange", update);
    Vue.component("router-view", { render: h => h(this.routeMap[this.app.curr].component) });
    Vue.component("router-link", {
      props: { to: { type: String, required: true } },
      render(h) { return h("a", { attrs: { href: `#${this.to}` } }, this.$slots.default); }
    });
  }
}
