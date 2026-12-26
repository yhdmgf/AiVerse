#!/bin/sh
# 场景：Node.js / 前端开发（Node.js + npm，可选 pnpm）
scenario_name_node() { echo "Node.js / 前端开发（Node.js + npm，可选 pnpm）"; }
install_scenario_node() {
    install_light_runtimes "node" || return $?
    install_pnpm_optional
}