# Build environment for TapSkip: JDK and Android SDK. Gradle comes from the wrapper.
FROM eclipse-temurin:21-jdk-noble@sha256:43151467884a80872f6b3683c08969a8d07188ce3d0c357da52bb7e931c350c1

ARG CMDLINE_TOOLS_ZIP=commandlinetools-linux-17093898_latest.zip
ARG CMDLINE_TOOLS_SHA1=004febf4fc1c08a429c3a8bb9811ce5b48c69652
ARG ANDROID_PLATFORM=platforms;android-37.2
ARG ANDROID_BUILD_TOOLS=build-tools;37.0.0

ENV ANDROID_HOME=/opt/android-sdk
ENV PATH=${PATH}:${ANDROID_HOME}/cmdline-tools/latest/bin:${ANDROID_HOME}/platform-tools

RUN apt-get update \
    && apt-get install -y --no-install-recommends curl unzip \
    && rm -rf /var/lib/apt/lists/*

RUN curl -fsSL -o /tmp/cmdline-tools.zip \
        "https://dl.google.com/android/repository/${CMDLINE_TOOLS_ZIP}" \
    && echo "${CMDLINE_TOOLS_SHA1}  /tmp/cmdline-tools.zip" | sha1sum -c - \
    && mkdir -p "${ANDROID_HOME}/cmdline-tools" \
    && unzip -q /tmp/cmdline-tools.zip -d /tmp/cmdline-tools \
    && mv /tmp/cmdline-tools/cmdline-tools "${ANDROID_HOME}/cmdline-tools/latest" \
    && rm -rf /tmp/cmdline-tools /tmp/cmdline-tools.zip

RUN yes | sdkmanager --licenses > /dev/null \
    && sdkmanager --install "${ANDROID_PLATFORM}" "${ANDROID_BUILD_TOOLS}" "platform-tools"

# Runs as root: on Docker Desktop for Windows, a non-root user cannot change file permissions in
# the bind-mounted repository, which Gradle and the Android plugin need to do.
ENV GRADLE_USER_HOME=/gradle-home
WORKDIR /workspace
