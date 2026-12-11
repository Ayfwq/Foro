(() => {
  const ds = (document.currentScript && document.currentScript.dataset) || {};
  axios.defaults.baseURL = "/api";
  axios.defaults.timeout = Number(ds.timeout || 8000);
  axios.interceptors.request.use(cfg => {
    const token = sessionStorage.getItem("token") || ds.auth || "";
    if (token) cfg.headers["authorization"] = token;
    return cfg;
  });
  axios.interceptors.response.use(
    resp => (ds.unwrap ? resp.data : resp),
    err => {
      if (!ds.noRedirect && err.response && err.response.status === 401 && err.config.url !== "/users/login") {
        sessionStorage.removeItem("user-info");
        sessionStorage.removeItem("token");
        location.href = "/login.html";
      }
      return Promise.reject(err);
    }
  );
})();

const util = {
  theme: { menuBGC: "#545c64", menuColor: "#4d9af8" },
  isRouteAlive: true,
  isLogin() { return !!sessionStorage.getItem("user-info"); },
  getUser() { return this.store.get("user-info"); },
  logout() {
    sessionStorage.removeItem("user-info");
    sessionStorage.removeItem("token");
    location.reload();
  },
  reload(that, isGlobal) {
    if (isGlobal) return location.reload();
    util.isRouteAlive = false;
    that.$nextTick(() => (util.isRouteAlive = true));
  },
  getUrlParam(name) {
    return new URLSearchParams(location.search).get(name) || "";
  },
  formatPrice(val) {
    if (typeof val === "string") return isNaN(val) || !val.trim() ? null : Math.round(Number(val) * 100);
    if (typeof val === "number") return (val / 100).toFixed(2);
  },
  store: {
    set(k, v) { sessionStorage.setItem(k, JSON.stringify(v)); },
    get(k) { return JSON.parse(sessionStorage.getItem(k)); },
    del(k) { sessionStorage.removeItem(k); }
  }
};
