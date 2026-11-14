/**
 * Mutiara Line station labels and hotspot centres taken from the supplied
 * 1600 × 862 route diagram. Hotspots use diagram coordinates, NOT GPS.
 * Station descriptions are intentionally limited to publicly grounded facts.
 * The diagram is a reference illustration and may differ from newer plans.
 */
const stationRows = [
  ['S31', 60, 52, 'Penang Sentral', '槟城中央车站', 'Penang Sentral', 'hub'],
  ['S30', 73, 139, 'Jalan Bagan Luar', '峇眼罗路', 'Jalan Bagan Luar', 'provisional'],
  ['S19', 234, 241, 'Macallum', '麦卡伦', 'Macallum', 'interchange'],
  ['S20', 61, 431, 'KOMTAR', '光大', 'KOMTAR', 'hub'],
  ['S18', 389, 241, 'Bandar Sri Pinang', '斯里槟榔城', 'Bandar Sri Pinang'],
  ['S17', 551, 241, 'Sungai Pinang', '双溪槟榔', 'Sungai Pinang'],
  ['S16', 716, 241, 'East Jelutong', '东日落洞', 'East Jelutong'],
  ['S15', 879, 241, 'Penang Waterfront', '槟城海滨', 'Penang Waterfront'],
  ['S14', 1041, 241, 'Gelugor', '牛汝莪', 'Gelugor'],
  ['S13', 1202, 241, 'Jalan Universiti', '大学路', 'Jalan Universiti'],
  ['S12', 1364, 241, 'Batu Uban', '峇都乌班', 'Batu Uban'],
  ['S11', 1481, 349, 'Sungai Dua', '双溪赖', 'Sungai Dua'],
  ['S10', 1481, 453, 'Sungai Nibong', '双溪里蒙', 'Sungai Nibong'],
  ['S09', 1481, 558, 'Bukit Jambul', '武吉占姆', 'Bukit Jambul'],
  ['S08', 1481, 662, 'SPICE', '会展中心', 'SPICE'],
  ['S07', 1366, 810, 'Jalan Tengah', '惹兰登雅', 'Jalan Tengah'],
  ['S06', 1203, 809, 'FIZ North', '自由工业区北', 'FIZ North'],
  ['S05', 1040, 809, 'FIZ South', '自由工业区南', 'FIZ South'],
  ['S04', 876, 809, 'Sungai Tiram', '双溪蒂南', 'Sungai Tiram'],
  ['S03', 712, 809, 'Penang International Airport', '槟城国际机场', 'Lapangan Terbang Antarabangsa Pulau Pinang'],
  ['S02', 550, 809, 'Permatang Damar Laut', '柏马当达玛劳', 'Permatang Damar Laut'],
  ['A01', 390, 809, 'PSR-A', '南部填海区A岛', 'PSR-A', 'provisional']
];

// Nearby destinations below are drawn from MRT Corp's published station descriptions.
// Keep them as contextual references rather than claimed exact coordinates.
const stationContext = {
  A01: ['Silicon Island / Penang South Reclamation', '硅岛与槟城南部填海区', 'Pulau Silikon dan tambakan selatan Pulau Pinang'],
  S02: ['Permatang Damar Laut and surrounding villages', '柏马当达玛劳及周边村落', 'Permatang Damar Laut dan kampung sekitar'],
  S03: ['Penang International Airport terminal', '槟城国际机场航站楼', 'Terminal Lapangan Terbang Antarabangsa Pulau Pinang'],
  S04: ['Sungai Tiram and the airport vicinity', '双溪蒂南及机场周边地区', 'Sungai Tiram dan kawasan berhampiran lapangan terbang'],
  S05: ['Bayan Lepas Free Industrial Zone', '峇六拜自由工业区', 'Zon Perindustrian Bebas Bayan Lepas'],
  S06: ['Snake Temple area', '蛇庙周边地区', 'Kawasan Tokong Ular'],
  S07: ['Pantai Hospital and Jalan Tengah', '班台医院及惹兰登雅', 'Hospital Pantai dan Jalan Tengah'],
  S08: ['SPICE Arena and recreation facilities', '槟城会展体育馆及休闲设施', 'Arena SPICE dan kemudahan rekreasi'],
  S09: ['Bukit Jambul commercial area', '武吉占姆商业区', 'Kawasan komersial Bukit Jambul'],
  S10: ['Sungai Nibong neighbourhood', '双溪里蒙居民区', 'Kawasan Sungai Nibong'],
  S11: ['Sungai Nibong express bus terminal', '双溪里蒙长途巴士总站', 'Terminal Bas Ekspres Sungai Nibong'],
  S12: ['Batu Uban and nearby public services', '峇都乌班及周边公共服务设施', 'Batu Uban dan perkhidmatan awam berdekatan'],
  S13: ['Universiti Sains Malaysia', '马来西亚理科大学', 'Universiti Sains Malaysia'],
  S14: ['Gelugor community and post office', '牛汝莪社区及邮局', 'Komuniti Gelugor dan pejabat pos'],
  S15: ['The Light City and the waterfront', '海滨新城及槟城海岸地区', 'The Light City dan kawasan persisiran pantai'],
  S16: ['East Jelutong residential area', '东日落洞住宅区', 'Kawasan perumahan Jelutong Timur'],
  S17: ['Fisherman’s Wharf and surrounding heritage area', '渔人码头与周边文化区', 'Fisherman’s Wharf dan kawasan warisan sekitarnya'],
  S18: ['Masjid Al Bukhary and local parks', '布哈里清真寺及周边公园', 'Masjid Al Bukhary dan taman berdekatan'],
  S19: ['Pasar Borong Pulau Mutiara area', '槟城珍珠批发市场周边', 'Kawasan Pasar Borong Pulau Mutiara'],
  S20: ['KOMTAR and George Town city centre', '光大及乔治市中心', 'KOMTAR dan pusat bandar George Town'],
  S30: ['Jalan Bagan Luar (provisional corridor)', '峇眼罗路暂定线路走廊', 'Jalan Bagan Luar (koridor stesen sementara)'],
  S31: ['KTM Butterworth and the ferry terminal', '北海铁路枢纽及渡轮码头', 'KTM Butterworth dan terminal feri']
};

export const mutiaraStations = stationRows.map(([code, x, y, en, zh, ms, type = 'planned']) => ({
  code,
  x,
  y,
  name: { en, zh, ms },
  nearby: {
    en: stationContext[code][0],
    zh: stationContext[code][1],
    ms: stationContext[code][2]
  },
  type
}));

export function stationName(station, locale) {
  return station?.name?.[locale] || '';
}

export function stationByCode(code) {
  return mutiaraStations.find(station => station.code === code) || null;
}
