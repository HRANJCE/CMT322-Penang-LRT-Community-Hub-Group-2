// Database contract: latitude then longitude. MapLibre contract: [longitude, latitude].
export function validPoint(point) {
  if (!point || point.latitude === '' || point.longitude === '' ||
    point.latitude == null || point.longitude == null)
    return false;
  const lat = Number(point.latitude), lng = Number(point.longitude);
  return Number.isFinite(lat) && Number.isFinite(lng) && Math.abs(lat) <= 90 && Math.abs(lng) <= 180;
}
export function lngLat(point) {
  if (!validPoint(point))
    return null;
  return [Number(point.longitude), Number(point.latitude)];
}
export function pointFromLngLat(point) {
  if (!point)
    return null;
  const latitude = Number(point.lat), longitude = Number(point.lng);
  return validPoint({ latitude, longitude })
    ? { latitude: Number(latitude.toFixed(7)), longitude: Number(longitude.toFixed(7)) }
    : null;
}
