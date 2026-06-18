#!/bin/sh
set -eu

config_file="/usr/share/nginx/html/aportal-widget-config.json"

json_escape() {
  printf '%s' "${1:-}" | sed 's/\\/\\\\/g; s/"/\\"/g'
}

json_bool() {
  case "$(printf '%s' "${1:-false}" | tr '[:upper:]' '[:lower:]')" in
    1|true|y|yes|on) printf 'true' ;;
    *) printf 'false' ;;
  esac
}

cat > "$config_file" <<EOF
{
  "baseUrl": "$(json_escape "${APORTAL_WIDGET_BASE_URL:-}")",
  "apiToken": "$(json_escape "${APORTAL_WIDGET_API_TOKEN:-}")",
  "chatbotId": "$(json_escape "${APORTAL_WIDGET_CHATBOT_ID:-}")",
  "chatMode": "$(json_escape "${APORTAL_WIDGET_CHAT_MODE:-plan}")",
  "title": "$(json_escape "${APORTAL_WIDGET_TITLE:-Stock Watcher AI}")",
  "primaryColor": "$(json_escape "${APORTAL_WIDGET_PRIMARY_COLOR:-#1D54A3}")",
  "position": "$(json_escape "${APORTAL_WIDGET_POSITION:-right}")",
  "open": $(json_bool "${APORTAL_WIDGET_OPEN:-false}")
}
EOF
