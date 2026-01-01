# Nater - 专业 Android NAT 穿透代理客户端

<div align="center">

![Nater](images/1.jpg)

**基于 GoProxy SDK 构建的专业级 NAT 穿透解决方案**

[![License](https://img.shields.io/badge/License-Proprietary-blue.svg)](LICENSE)

</div>

---

## 项目简介

Nater 是一款专为 Android 平台设计的 NAT 穿透代理客户端，基于业界领先的 [GoProxy SDK](https://github.com/snail007/goproxy-sdk-commercial) 构建。

通过先进的 NAT 穿透技术，Nater 能够帮助用户在任何网络环境下建立稳定、安全的 HTTP 代理连接，支持端口映射与持久化服务运行。

---

## 核心功能

| 功能 | 描述 |
|------|------|
| **NAT 穿透** | 智能穿透各类 NAT 环境，自动适应复杂网络架构 |
| **HTTP 代理** | 高性能 HTTP 代理服务，支持认证与加密传输 |
| **端口映射** | 灵活配置本地与远程端口映射规则 |
| **后台运行** | 支持前台服务模式，系统重启后自动恢复连接 |
| **智能省电** | 自动适配系统省电策略，确保服务持续在线 |
| **自启动管理** | 一键配置系统自启动权限，简化部署流程 |

---

## 快速开始

### 1. 获取授权码

首次使用需联系服务商获取授权码。

![授权过程](images/1.jpg)

### 2. 配置代理服务

根据实际需求配置 HTTP 代理参数与认证信息。

![代理配置](images/5.jpg)

### 3. 启动服务

配置完成后点击连接，即可建立 NAT 穿透隧道。

![状态页面](images/7.jpg)

---

## 配置说明

### 穿透配置

在穿透配置页面设置本地监听端口与远程映射地址。

![穿透配置](images/6.jpg)

### 代理配置

配置代理服务器地址、认证方式及传输参数。

![代理配置](images/5.jpg)

### 系统设置

根据设备型号配置省电白名单与自启动权限。

![设置页面](images/4.jpg)

---

## 常见问题

### Q: 连接成功后无法访问外网？

A: 请检查：
1. 代理配置中的服务器地址与端口是否正确
2. 认证信息是否有效
3. 本地防火墙是否拦截了代理端口

### Q: 应用被系统省电策略限制？

A: 请在系统设置中：
1. 将 Nater 添加至省电白名单
2. 关闭省电模式或为 Nater 启用后台运行权限

### Q: 如何确保服务在系统重启后自动运行？

A: 请在设置页面启用「内网穿透服务自启动」选项，并确保已在系统设置中授予应用自启动权限。

![自启动设置](images/4.jpg)

---

## SDK 授权

本项目依赖 GoProxy 商业版 SDK，请前往以下地址下载：

**SDK 下载地址**：https://github.com/snail007/goproxy-sdk-commercial/releases

如有授权需求或技术咨询，请访问 [GoProxy 官网](https://www.goproxy.win/)。

---

## 开发者

[Nater Team](https://github.com/snail007)

---

*Nater - 专业级 NAT 穿透代理解决方案*
