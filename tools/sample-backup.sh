#!/bin/bash
# Prints an OG Launcher backup with 30 days of made-up use, for testing. Same numbers every time.
#   tools/sample-backup.sh > sample.json
midnight=$(date -v0H -v0M -v0S +%s 2>/dev/null || date -d "today 00:00" +%s)
awk -v midnight="$midnight" 'BEGIN {
  srand(7); n = split("com.android.chrome com.google.android.apps.photos com.google.android.apps.messaging com.google.android.youtube com.google.android.apps.maps com.google.android.gm", app, " ")
  minutes = "35 12 28 55 8 15"; split(minutes, base, " ")
  printf "{\"format\":\"og-launcher-backup\",\"version\":1,\"settings\":[],"
  printf "\"app\":[],\"tile\":[[\"folder:sample\",\"MEDIUM\",0,null],[\"com.android.settings/com.android.settings.Settings\",\"SMALL\",1,\"folder:sample\"]],\"folder\":[[\"folder:sample\",\"Tools\"]],\"session\":["
  for (d = 29; d >= 1; d--) for (i = 1; i <= n; i++) {
    visits = 2 + int(rand() * 4); grow = (d <= 7 && i == 4) ? 1.9 : 1
    for (v = 0; v < visits; v++) {
      start = midnight - d * 86400 + 8 * 3600 + int((v + rand() * 0.6) * 14 * 3600 / visits) + i * 97
      long = int(base[i] * grow * 60 / visits * (0.6 + rand() * 0.8))
      printf "%s[\"%s\",%d000,%d000]", (c++ ? "," : ""), app[i], start, start + long
    }
  }
  printf "],\"unlock\":["; c = 0
  for (d = 29; d >= 1; d--) for (u = 0; u < 30 + int(rand() * 25); u++) printf "%s[%d]", (c++ ? "," : ""), (midnight - d * 86400 + 28800 + u * 900) * 1000 + int(rand() * 900)
  printf "],\"state\":[[%d000,%d000]],\"lock\":[", midnight, midnight - 29 * 86400; c = 0
  for (d = 12; d >= 1; d--) { s = midnight - d * 86400 + 36000; m = 15 + 5 * int(rand() * 8); done = (d == 9) ? "false" : "true"; printf "%s[%d000,%d,%d000,%s,%d]", (c++ ? "," : ""), s, m * 60000, s + (done == "true" ? m * 60 : 300), done, int(rand() * 4) }
  printf "],\"allowed\":[],\"limit\":[[\"com.google.android.youtube\",45,127,false]]}\n"
}'
