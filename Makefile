PREFIX ?= $(HOME)/.local
ADB ?= adb
NAME := yhwh-alarm
APK := build/outputs/apk/debug/ten-is-time-debug.apk
GRADLE_CHECK := testDebugUnitTest lintDebug

.PHONY: build check install uninstall device
build:
	$(call gradle,assembleDebug)

check:
	$(call gradle,$(GRADLE_CHECK))

define gradle
@if test -f /etc/NIXOS && test -z "$${ANDROID_HOME}$${ANDROID_SDK_ROOT}" && command -v nix-shell >/dev/null; then \
	nix-shell shell.nix --run './gradlew $(1)'; \
else \
	test -n "$${ANDROID_HOME}$${ANDROID_SDK_ROOT}" || { echo 'Install Android SDK platform 36 and set ANDROID_HOME or ANDROID_SDK_ROOT.' >&2; exit 1; }; \
	./gradlew $(1); \
fi
endef

install: build
	install -Dm755 "bin/$(NAME)" "$(DESTDIR)$(PREFIX)/bin/$(NAME)"
	install -Dm644 "$(APK)" "$(DESTDIR)$(PREFIX)/share/$(NAME)/$(NAME)-debug.apk"

device: build
	"$(ADB)" install -r "$(APK)"

uninstall:
	rm -f "$(DESTDIR)$(PREFIX)/bin/$(NAME)" "$(DESTDIR)$(PREFIX)/share/$(NAME)/$(NAME)-debug.apk"
