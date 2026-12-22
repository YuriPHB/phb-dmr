#!/bin/bash
# Confere assinatura/versao do APK celular (precisa apksigner do Android SDK)
APK="${1:-PHB-DMR-celular.apk}"
apksigner verify --print-certs "$APK" && echo "Assinatura OK: $APK"
