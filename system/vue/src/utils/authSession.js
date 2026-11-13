/**
 * 独立标签页登录态：每个页面会话持有自己的 JWT。
 * 切勿把账号 Token 再写回 localStorage（同源多标签页会相互覆盖）。
 * 语言偏好仍由原有 i18n 模块管理，不在这里更改。
 */
const ACCOUNT_KEY = 'xm-user';
export function getSessionUser() {
  try {
    const value = sessionStorage.getItem(ACCOUNT_KEY);
    const parsed = value ? JSON.parse(value) : {};
    return parsed && typeof parsed === 'object' && !Array.isArray(parsed) ? parsed : {};
  }
  catch {
    return {};
  }
}
export function setSessionUser(account) {
  if (!account || typeof account !== 'object' || !account.token) {
    throw new Error('Invalid account session');
  }
  sessionStorage.setItem(ACCOUNT_KEY, JSON.stringify(account));
}
export function removeSessionUser() {
  sessionStorage.removeItem(ACCOUNT_KEY);
}
/** 清掉旧版本跨标签共享的 Token；不会影响各页面自己的 sessionStorage。 */
export function removeLegacySharedUser() {
  try {
    localStorage.removeItem(ACCOUNT_KEY);
  }
  catch { /* browser storage disabled */ }
}
