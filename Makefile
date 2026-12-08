PREFIX ?= $(HOME)/.local
ADB ?= adb
NAME := yhwh-alarm
APK := build/outputs/apk/debug/ten-is-time-debug.apk
GRADLE_CHECK := testDebugUnitTest lintDebug
APK_PUBLISHER_REPO ?= https://github.com/thedynamiclinker/the-root-enterprise.git
APK_PUBLISHER_SOURCE ?= $(if $(wildcard ../../../bin/publish-yhwh-apk),$(abspath ../../..),$(CURDIR)/src/root-enterprise)

.PHONY: build check install uninstall device apk-publish publish-apk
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

apk-publish: build
	@if test ! -d "$(APK_PUBLISHER_SOURCE)" && test "$(APK_PUBLISHER_SOURCE)" = "$(CURDIR)/src/root-enterprise"; then \
		mkdir -p src && git clone --depth 1 --branch master -- "$(APK_PUBLISHER_REPO)" "$(APK_PUBLISHER_SOURCE)"; \
	fi
	@test -x "$(APK_PUBLISHER_SOURCE)/bin/publish-yhwh-apk" \
		|| { echo 'Set APK_PUBLISHER_SOURCE to a Root Enterprise checkout with bin/publish-yhwh-apk.' >&2; exit 1; }
	"$(APK_PUBLISHER_SOURCE)/bin/publish-yhwh-apk" alarm "$(APK)"

publish-apk: apk-publish

uninstall:
	rm -f "$(DESTDIR)$(PREFIX)/bin/$(NAME)" "$(DESTDIR)$(PREFIX)/share/$(NAME)/$(NAME)-debug.apk"
