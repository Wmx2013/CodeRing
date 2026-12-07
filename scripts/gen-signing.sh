#!/usr/bin/env bash
# 生成一套「手机端 + 手环端」通用的自签名证书。
#
# 互传的前提：APK 与 RPK 的包名相同、签名证书相同。
# 本脚本一次性产出：
#   app/signing/debug.jks              Android 端 keystore（PKCS12）
#   app/signing/certificate.pem        公钥证书（PEM）
#   app/signing/private.pem            私钥（PKCS#8，PEM）
#   app/signing/signing.local.properties  AGP 读取的密码配置
#   band-app/sign/{debug,release}/*     快应用打包用的同一套证书
#
# 用法：  bash scripts/gen-signing.sh            # 随机密码
#        bash scripts/gen-signing.sh myPassword  # 指定密码
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
ALIAS="codering"
STOREPASS="${1:-$(openssl rand -hex 12)}"
DN="CN=CodeRing, O=CodeRing, C=CN"

APPSIGN="$ROOT/app/signing"
BANDSIGN="$ROOT/band-app/sign"
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT

mkdir -p "$APPSIGN" "$BANDSIGN/debug" "$BANDSIGN/release"

echo "==> 1/4 生成 keystore"
keytool -genkeypair \
  -keystore "$APPSIGN/debug.jks" \
  -storetype PKCS12 \
  -alias "$ALIAS" \
  -keyalg RSA -keysize 2048 -validity 10000 \
  -dname "$DN" \
  -storepass "$STOREPASS" -keypass "$STOREPASS"

echo "==> 2/4 导出公钥证书"
keytool -exportcert -rfc \
  -keystore "$APPSIGN/debug.jks" -alias "$ALIAS" \
  -storepass "$STOREPASS" \
  -file "$APPSIGN/certificate.pem"

echo "==> 3/4 导出 PKCS#8 私钥"
keytool -importkeystore \
  -srckeystore "$APPSIGN/debug.jks" -srcstoretype PKCS12 \
  -srcalias "$ALIAS" -srcstorepass "$STOREPASS" \
  -destkeystore "$TMP/out.p12" -deststoretype PKCS12 \
  -destalias "$ALIAS" -deststorepass "$STOREPASS" >/dev/null 2>&1
if ! openssl pkcs12 -in "$TMP/out.p12" -passin "pass:$STOREPASS" -nodes -nocerts -legacy -out "$TMP/key.pem" 2>/dev/null; then
  openssl pkcs12 -in "$TMP/out.p12" -passin "pass:$STOREPASS" -nodes -nocerts -out "$TMP/key.pem"
fi
openssl pkcs8 -topk8 -nocrypt -in "$TMP/key.pem" -out "$APPSIGN/private.pem"
chmod 600 "$APPSIGN/private.pem"

echo "==> 4/4 写入密码配置并同步到手环端"
cat > "$APPSIGN/signing.local.properties" <<PROP
storePassword=$STOREPASS
keyAlias=$ALIAS
keyPassword=$STOREPASS
PROP
chmod 600 "$APPSIGN/signing.local.properties"

for variant in debug release; do
  cp "$APPSIGN/certificate.pem" "$BANDSIGN/$variant/certificate.pem"
  cp "$APPSIGN/private.pem" "$BANDSIGN/$variant/private.pem"
  chmod 600 "$BANDSIGN/$variant/private.pem"
done

echo
echo "完成。证书指纹："
openssl x509 -in "$APPSIGN/certificate.pem" -outform der | sha256sum | awk '{print "  SHA-256 " $1 }'
echo "  keystore 密码：$STOREPASS   （已写入 app/signing/signing.local.properties，勿提交）"
