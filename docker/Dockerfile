# Linux desktop served to the browser (Selkies), for driving MagicDraw from an agent.
# MagicDraw is not in the image: it comes from the worktree's build/install (see compose.yaml).

# The JetBrains Runtime major version must match the Java version MagicDraw runs on (jvmVersion in
# gradle.properties: 21 for 2026x).
# JetBrains Runtime 21, SDK variant: the JVM with enhanced class redefinition
# (-XX:+AllowEnhancedClassRedefinition), plus the JDK tools such as jdb.
# This stage runs on the build machine's own architecture ($BUILDPLATFORM): under amd64 emulation
# on Apple Silicon, tar cannot unpack the archive ("Cannot open: Function not implemented").
# TARGETARCH is the image's architecture (amd64 or arm64); JetBrains names its archives x64 or aarch64.
FROM --platform=$BUILDPLATFORM lscr.io/linuxserver/webtop:ubuntu-xfce AS jbr
ARG TARGETARCH
ARG JBR_VERSION=21.0.11
ARG JBR_BUILD=b1163.125
RUN case "${TARGETARCH}" in \
      amd64) JBR_ARCH=x64 ;; \
      arm64) JBR_ARCH=aarch64 ;; \
      *) echo "Unsupported architecture: ${TARGETARCH}" >&2; exit 1 ;; \
    esac \
 && curl -fsSL -o /tmp/jbr.tar.gz \
      "https://cache-redirector.jetbrains.com/intellij-jbr/jbrsdk-${JBR_VERSION}-linux-${JBR_ARCH}-${JBR_BUILD}.tar.gz" \
 && mkdir -p /opt/jbr \
 && tar -xzf /tmp/jbr.tar.gz -C /opt/jbr --strip-components=1 \
 && rm /tmp/jbr.tar.gz

FROM lscr.io/linuxserver/webtop:ubuntu-xfce

# Agent tools (xdotool: keys and clicks, wmctrl: windows, scrot: screenshots), fonts,
# libraries for MagicDraw's embedded Chromium (Power'By), and Tk for md-mark (the click mark).
RUN apt-get update \
 && apt-get install -y --no-install-recommends \
      curl \
      ca-certificates \
      xdotool \
      wmctrl \
      scrot \
      fonts-dejavu-core \
      fonts-liberation \
      libnss3 \
      libgbm1 \
      libasound2t64 \
      python3-tk \
 && rm -rf /var/lib/apt/lists/*

COPY --from=jbr /opt/jbr /opt/jbr
COPY --chmod=755 md-run mdctl md-mark /usr/local/bin/
