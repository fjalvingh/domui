# Replacing Selenium with Playwright in DomUI's UI test framework

Status: **step 1 (investigation) and step 2 (DomUI) done** (see [Step 2 result](#step-2-result-2026-12-07)); step 3 (the Portal) next.

The plan has three steps:

1. Investigate (this document).
2. Rebuild `integrations/to.etc.domui.selenium` on Playwright, port the demo's ITs, and validate against the baseline below.
3. Update the Portal (`java/ui/mgmtweb`) tests, poms, CI and the QA instructions.

## 1. What there is now

### The DomUI module (`integrations/to.etc.domui.selenium`, ~5,800 lines)

It is built on **Selenium 3.141.59** (2018), with `webdrivermanager` 6.1.0 downloading chromedriver.

| Part | Lines | What it is |
|---|---|---|
| `WebDriverConnector` | 2,600 | The facade every test uses: one thread-local instance per thread; `By`-based find/wait/verify; `openScreen` (DomUI URL calculation); AJAX sync; alerts, frames and windows; select handling; screenshots. |
| `WebDriverCommandBuilder` | 225 | `c().click().on(testid)` style fluent commands, with optional waits. |
| `WebDriverFactory`, `MyChromeDriver*`, `ChromeExtender`, `*ScreenshotHelper`, `MyPhantomDriverService`, `BrowserModel`, `WebDriverType` | ~1,000 | Browser plumbing: IE, Edge 14/15, BrowserStack, remote hub, chromedriver lookup, a DevTools screenshot workaround, and `~/.fonts.conf` / fontconfig workarounds for anti-aliasing. **Playwright makes almost all of this unnecessary.** |
| `AbstractWebDriverTestBase`, `AbstractWebDriverTest`, `AbstractSinglePageWebDriverTest`, `JUnitTestCompletedRule` | ~320 | JUnit 4 base classes, plus a `@Rule` that takes a screenshot on failure and then resets the connector. |
| `ScreenInspector` | 175 | Crops a full-page screenshot to an element, used for pixel layout tests. |
| `poproxies/Cp*`, `AbstractCpPage`, ... (38 classes) | ~1,500 | Page-object proxies for DomUI components. Each takes a `Supplier<String>` CSS selector. |

**How it keeps up with AJAX.** After every action, `handleAfterCommandCallback()` polls `findElements` until the `ui-io-blk` / `ui-io-blk2` overlay has gone. DomUI adds that overlay on jQuery `ajaxStart` (`domui.main.ts`, `domui.busy.ts`). There is also `waitAnswer(action)`, which polls `WebUI.getReplyId()` until it changes; mgmtweb calls it 251 times. With `-Ddomui.selenium` the server turns off keep-alive and auto-refresh polling, so that idle pages really are idle.

### The page-object generator in DomUI core

`to.etc.domui.uitest.pogenerator` (~2,300 lines, in `to.etc.domui`) runs in test-UI mode and generates `PO*Base` classes. The code it emits refers to the `Cp*` classes and `WebDriverConnector` **by name only**, as string constants, and to CSS selector strings. It uses **no Selenium types**. 38 generated `*Base` classes are committed in mgmtweb.

### Who uses it

| Where | Files | How |
|---|---|---|
| `java/ui/mgmtweb/src/test` | 187 of 233 | 33 test classes (32 `IT*`, 1 `RT*`) and ~150 POs. Nearly everything goes through `Cp*` and `wd()`. **38 files** import Selenium types directly. |
| `java/domui/to.etc.domui.demo/src/test` | 24 | 77 ITs. `ITMaxGraphPanel` uses `Actions` for drag, keyboard and offset clicks. The layout tests use `ScreenInspector` and pixel analysis. |
| `portalcore`, `ui/sharedui`, `ui/mgmtui` poms | - | They declare `to.etc.domui.selenium` at test scope but **no code uses it**. |
| `ui/mgmtweb/pom.xml` | - | Declares it at **compile scope in a WAR module**, so Selenium, webdrivermanager and junit are packaged into the WAR. |

No production code uses Selenium.

**Raw Selenium in mgmtweb**, all of which must change:

| Construct | Count | Where |
|---|---|---|
| `By.xpath` | 55 | 14 files |
| `By.cssSelector` | 17 | |
| `WebElement` | ~270 | in POs, returned from `wd().findElement(...)` |
| `wd().driver().switchTo().frame/defaultContent` | 23 | `ITDefDetailPage` / `PODefCommentEditor`: CKEditor iframe |
| `driver().switchTo().alert()` | | `AbstractUITest` |
| `driver().navigate().to/back` | 10 | 5 login/user ITs |
| `CpComboFixed2.getSelect()` | 23 | returns a Selenium `Select`; mostly in `RTCreateCloudEnv` |
| `JavascriptExecutor` | | `AceEditorHelper`, `POEnvironmentCreatePage` |
| `Keys.ENTER` | 1 | |

`Actions`, `ExpectedConditions` and `WebDriverWait` are **not** used in mgmtweb.

**Connector API not used outside the module:** frames, alerts, window switching, `timed()`, `waitAlert*`, `switchToWindow*`, the out-of-band request code, and the `present()/visible()/clickable()` waits of the command builder. All of these can be dropped or redesigned freely.

### Configuration and CI

- Settings come from `~/.test.properties` or `-D`, through `TUtilTestProperties`: `webdriver.url`, `webdriver.hub` (`browser[@hub-url]`), `webdriver.waittimeout`, `forcelocale`, `webdriver.chrome.*`, `domui.webdriver.html`.
- CI: `/.github/workflows/full_build.yml` runs the UI tests on the self-hosted `uitest` runner, with local Chrome. `create-test6.yml` runs `RT*` against a deployed environment. There is no Selenium grid or Docker.
- DomUI's own CI (`java/domui/.github/workflows/build.yml`) runs the demo ITs on `ubuntu-latest`.

### Baseline (measured 2026-12-07, local Chrome, headless)

`mvn21 verify -pl to.etc.domui.demo`: **77 ITs: 60 pass, 17 `@Ignore`d, 0 failures**, about 40 s of test time. Step 2 has to reach at least this.

### Pre-existing problems found on the way

- mgmtweb tests that run on JUnit 5 (9 files, `@ParameterizedTest`) do not get the DomUI `@Rule`s. For them there is **no per-test reset and no failure screenshot**, so one test's cookies and session leak into the next.
- `qa-automation.instructions.md` tells authors to use `ExpectedConditions`, which nobody uses. `qa-write-test.prompt.md` refers to a non-existent `selenium-junit.instructions.md`. `test-automation-coder.agent.md` describes a "Selenium 4 / WebDriverManager / BaseTest" stack that does not exist here.

## 2. Playwright for Java: what it brings

- **Artifact:** `com.microsoft.playwright:playwright` 1.65.2, Apache-2.0.
- **Runtime dependencies:** `driver`, `driver-bundle`, `gson`, `jspecify`, `opentest4j`. JUnit and slf4j-simple are test or provided scope, so they do not leak.
- **Size:** `driver-bundle` is **230 MB**. It bundles the Node-based driver for all platforms.
- **Browsers:** downloaded on first use to `~/.cache/ms-playwright`, pinned to the Playwright version. Alternatively it can use the installed Chrome (`channel=chrome`).
- **Dependency convergence:** the root pom pins **gson 2.9.0** and Playwright wants 2.15.0, so gson must be bumped. opentest4j 1.3.0 versus Jupiter 5.9's 1.2.0 needs a pin. Every pom change needs Architecture's OK.
- **Dependencies removed:** `selenium-java`, `webdrivermanager`, `httpclient5`/`httpcore5`/`okio` (only there for Selenium), and the byte-buddy and xml-apis exclusions.

### Concept mapping

| Selenium (now) | Playwright | Consequence |
|---|---|---|
| `WebDriver`, one per thread, reset by deleting cookies | `Playwright` + `Browser` per thread; a **new `BrowserContext` + `Page` per test** | Real isolation (cookies, storage, all windows) for milliseconds of cost. `reset()`, `clearAlert()` and the cookie hack go away. |
| `By` (eager locator) | `Locator` (lazy, re-resolved on every use, **strict**) | `By` disappears from the public API. |
| `WebElement` (a snapshot, can go stale) | `Locator`, or `ElementHandle` (discouraged) | Methods that return `WebElement` must return `Locator`. "Staleness" no longer exists as a concept (see `waitForRefreshOf`). |
| Explicit waits (`WebDriverWait`, `ExpectedConditions`, own `timed()` polling) | **Auto-waiting**: every action waits until the element is attached, visible, stable, enabled and receives events | Most `wait*` methods and the builder's `present()/visible()/clickable()` become unnecessary. |
| One-shot `verify*` / `assertTrue(isVisible(...))` | **Web-first assertions**: `assertThat(locator).hasText(...)`, retried until timeout | The biggest source of flakiness goes away, provided the facade uses them. |
| `sendKeys` (real keystrokes) | `fill()` (sets the value, fires `input`) or `pressSequentially()` (keystrokes) | A behaviour difference, see the risks below. |
| `Keys` enum, `Actions` | Key strings (`"Control+Z"`), `page.keyboard()`, `page.mouse()`, `locator.dragTo()` | Needs a small key type of our own (decision 2). |
| `Select` | `locator.selectOption(...)` | `CpComboFixed2.getSelect()` has to go. |
| `switchTo().alert()` (a modal state that must be cleared) | Dialog **events**: auto-dismissed unless a handler is registered | Alerts no longer block the session. The workarounds in `AbstractUITest` disappear. |
| `switchTo().frame()` (stateful) | `frameLocator(...)` (stateless, scoped) | The CKEditor PO returns a scoped locator instead of switching. |
| `getWindowHandles()` polling | `context.waitForPage(action)` / `page.waitForPopup(action)` | |
| DevTools screenshot workaround, `ScreenInspector` crop | `page.screenshot()`, `locator.screenshot()` | ~400 lines removed. |
| `RemoteWebDriver` to a hub, BrowserStack | `chromium().connect(wsEndpoint)` to a Playwright server | The `webdriver.hub=...@url` syntax changes. Nothing in CI uses a hub today. |
| Locale via Chrome arguments; window-resize workaround | `newContext().setLocale("en-US").setViewportSize(1280, 1024)` | |
| Our own out-of-band HTTP with copied cookies | `context.request()` (shares the cookies) | That code is unused and can go. |

## 3. Design for step 2

### Lifecycle

- Per thread: one `Playwright` and one launched `Browser`. Playwright objects are not thread-safe, which fits the existing thread-local model.
- Per test: a fresh `BrowserContext` and `Page`, closed after the test.
- The failure hook (JUnit 4 `TestWatcher`) runs **before** the context is closed, so it can save a screenshot and the trace.
- Add a **JUnit 5 extension** that does the same, so the Jupiter tests in mgmtweb finally get isolation and failure artifacts.

### AJAX synchronisation

Clicks are mostly self-synchronising already: the `ui-io-blk` overlay covers the page, so Playwright's "receives events" check waits for it to go. `fill`, `selectOption` and reads do not wait, and a server response can rebuild the DOM after the action returns.

So after every mutating action the connector still waits for DomUI to be idle. It does that with one in-browser `page.waitForFunction("() => !WebUI.isUIBlocked()")` instead of Java-side `findElements` polling every 250 ms. `waitAnswer` stays as it is, implemented as a `waitForFunction` on `WebUI.getReplyId()`.

A DomUI-side `WebUI.isIdle()` that also counts deferred requests (typeahead timers and the like) would be more robust still. That is optional and can come later.

### Typing

The current `text()` sends Ctrl+Home, Ctrl+Shift+End, Delete and then the keystrokes. DomUI reads input values from the DOM when it builds each request (`WebUI.getInputFields`), so `fill()` is enough for plain inputs. Controls that react to key events (`LookupInput2` typeahead, `SearchInput`) need real keystrokes.

Proposed behaviour:
- `type()` = `fill()` for the text, then `press()` for a trailing `\t` / `\n` and for keys.
- An explicit `typeKeys()` uses `pressSequentially`.

This must be validated by the demo ITs (`ITTestLookupInput2`, `ITTestText2Behavior`).

### Strict locators

Playwright refuses an action on a locator that matches more than one element. Selenium silently took the first. This will **surface ambiguous selectors in existing POs**. That is a good thing, but it will cost fixes in step 3. `.first()` is the escape hatch, but it should not be the default.

### Test ids

`playwright.selectors().setTestIdAttribute("testid")` makes `page.getByTestId("x")` match DomUI's `testid` attribute directly.

### What happens to each class

| Class | Action |
|---|---|
| `WebDriverFactory`, `MyChromeDriver*`, `MyPhantomDriverService`, `ChromeExtender`, `ChromeScreenshotHelper`, `DefaultScreenshotHelper`, `IWebdriverScreenshotHelper`, `UrlDoesNotContain`, `BrowserModel` (IE/Edge entries), `WebDriverType.BROWSERSTACK` | **Delete.** A small `BrowserFactory` replaces them: chromium, firefox or webkit; headless or headed; local or `connect`. |
| `WebDriverConnector` | **Rewrite** on `Page`. Keep the DomUI-specific parts: `openScreen` / `calculatePageURL` / `isUrlFor`, the URL calculator, the idle sync, `waitScreen`, `waitAnswer`. Drop the unused alert, frame, window and `timed` APIs. Every method moves from `By` to `Locator`/`String`. `verify*` become web-first assertions. |
| `WebDriverCommandBuilder` | Keep `click/type/check` and `on(testid)`. The wait modifiers become no-ops or are removed (decision 3). |
| `ScreenInspector` | Implement on `locator.screenshot()`. No more cropping or truncation logic. |
| `Cp*` proxies | Same constructors (`connector`, `Supplier<String>`), so generated code does not change. Internals move to `Locator`. `getInputElement()` / `getElement()` return `Locator`. `CpComboFixed2.getSelect()` is replaced by `selectByLabel/Index/Value`. |
| `pogenerator` | No change if class names stay (decision 1). Otherwise only the string constants change. |
| `DomApplication` `domui.selenium` flag | Keep. Possibly rename the property later (`domui.uitest`), accepting both. |

## 4. Impact on the Portal (step 3)

- **POMs:**
  - Remove the dead `to.etc.domui.selenium` dependencies from `portalcore`, `ui/sharedui` and `ui/mgmtui`.
  - In `mgmtweb`, change it to **test scope**, which takes Selenium (and soon Playwright's 230 MB) out of the WAR.
  - Bump gson in the root pom and pin opentest4j.
- **Tests in mgmtweb** (about 38 files; the ~150 POs that only use `Cp*` should compile unchanged):
  - `WebElement` / `By` in POs become `Locator`. Mechanical, ~270 references.
  - The `wd().driver().navigate().to(url)` calls (10) become a connector `navigate(url)`.
  - The CKEditor iframe switching (`ITDefDetailPage`, `PODefCommentEditor`, 23 calls) becomes a `FrameLocator` returned by the PO.
  - Alert handling in `AbstractUITest` becomes a dialog listener that logs and marks the test. The `UnhandledAlertException` retry code goes away.
  - `getSelect()` users (`RTCreateCloudEnv`, 23 calls) move to the new select methods.
  - `AceEditorHelper` and `POEnvironmentCreatePage` move to `locator.evaluate(...)`.
  - **Strictness failures** have to be fixed as they show up. This cannot be counted in advance; it shows up only when the suite runs.
- **CI:**
  - The `uitest` runner needs the Playwright browser, either through `mvn exec:java -e -D exec.mainClass=com.microsoft.playwright.CLI -D exec.args="install chromium"` once per version, or with `channel=chrome` to keep using the installed Chrome.
  - Upload traces and screenshots of failed tests as artifacts.
  - DomUI's own `build.yml` needs the same install step.
- **Docs and instructions:**
  - `qa-automation.instructions.md`, `CLAUDE.md` ("Selenium + JUnit"), the `run-mgmtweb` skill, the three `.github/agents/*` files and `qa-write-test.prompt.md`.
  - In DomUI, the IMPROVEMENT plan and log, which refer to "Selenium ITs".

## 5. Playwright concepts and ways of working the facade would *not* use

| Concept | Would the facade use it? | Importance / recommendation |
|---|---|---|
| **Auto-waiting actions** | Yes, implicitly. The explicit `wait*` API would remain beside it, which is redundant and invites new `wait()` calls. | **High.** Deprecate the explicit waits instead of re-implementing them one-to-one. |
| **Web-first (retrying) assertions** (`assertThat(locator)`) | Only if `verify*` is rebuilt on them. Tests that do `Assert.assertTrue(po.isVisible())` (very common in mgmtweb, 58× `wd().assertTrue`) still check only once. | **High.** This is the main remaining source of flakiness. Add retrying PO assertions (`po.button().assertVisible()`, or expose `Locator` so tests can `assertThat` it) and update the QA instructions to forbid assert-on-boolean-snapshot. |
| **Locators as the unit, not element snapshots** | Yes, after the `WebElement` → `Locator` change. | High, and it comes with the change. |
| **Strict locators** | Yes. | Medium. It causes fixes in step 3, but it finds real ambiguity. |
| **Context per test** (isolation) | Yes, as designed. | **High.** It also fixes the JUnit 5 leak. |
| **`storageState` reuse** (log in once, reuse the session) | No. mgmtweb logs in through a signature URL parameter on each `openScreen`, which is already cheap. | Low. Not worth it now. |
| **Tracing** (`trace.zip`: DOM snapshots, network, console and actions per step, opened with the Trace Viewer) | Not unless we add it. | **High for CI debugging.** It is far more useful than the current single failure screenshot and the `domui.webdriver.html` dump. Recommend: always trace, keep it only for failed tests, write it next to the failsafe reports. |
| **Video recording** | No. | Low. The trace covers it. |
| **User-facing locators** (`getByRole`, `getByLabel`, `getByText`) | No. DomUI addresses things by `testid` (via `getByTestId`) and generated CSS. | Low for this code base. Generated POs plus `testid` are a sound strategy, and role-based locators would conflict with the generator. Hand-written POs could use `getByRole` where they now use XPath on text. |
| **Network interception / mocking** (`page.route`) | No. | Low. It could replace parts of `FakeZigServer` later, but that server is also used server-side. |
| **Parallel test execution** | Not now. The thread-local design allows it, but mgmtweb tests share one test database and one Jetty. | Medium, later. |
| **Codegen / Inspector** (`PWDEBUG=1`) | Available for free when debugging locally (headed mode plus pause). | Medium. Document it. Codegen output does not fit the PO style. |
| **JUnit 5 fixtures** (`@UsePlaywright`) | No. Our own base classes and extension do this, so JUnit 4 and 5 can share one lifecycle. | Low. |
| **Event-based dialogs and popups** | Yes, as the replacement for alert and window polling. | Comes with the change. |

**Conclusion:** using Playwright only as a "faster Selenium" behind the same facade would leave its two biggest benefits on the table: **retrying assertions** and **tracing**. Both are cheap to add in step 2 and should be part of it. The explicit waits should be deprecated rather than carried over.

## Step 2 result (2026-12-07)

**Validation:** `mvn21 verify -pl to.etc.domui.demo`, on Playwright's Chromium 1255, headless: **76 ITs, 59 pass, 17 `@Ignore`d, 0 failures**. That is the baseline: 77 tests and 60 passing before, minus `ITTestLookupInput2Layout.testChromeExtension`, which tested the deleted `ChromeExtender` screenshot workaround.

**What was built:**

- **Module:** `integrations/to.etc.domui.selenium` is now `integrations/to.etc.domui.playwright`. Selenium, webdrivermanager and okio are gone from DomUI's poms. Playwright 1.65.2 brings gson 2.15.0, opentest4j 1.3.0 and jspecify 1.0.1, all pinned in DomUI's `dependencyManagement`. jspecify was needed because log4j-api asks for 1.0.0.
- **`WebDriverConnector`:**
  - One `Playwright` and `Browser` per thread. Each test gets a new `BrowserContext` and `Page`, so cookies and sessions do not leak between tests.
  - DomUI's AJAX sync is `waitForIdle()`, which waits for the `.ui-io-blk` overlay to go away. `click`, `type`, `check`, `select` and `press` all end with it.
  - Dialogs are accepted and their messages recorded; `takeDialogMessages()` returns them.
  - `expect(...)` gives Playwright's retrying `LocatorAssertions`. The default assertion timeout is set by `webdriver.asserttimeout` and is 15 s.
- **Typing:** typing is key by key (`pressSequentially`) and not `fill`, because DomUI filters numeric input and has typeahead.
- **Keys:** the `UiKey` enum replaces Selenium's `Keys`.
- **Browser:** `BrowserModel` chooses chromium, firefox or webkit, headless or headed. `webdriver.hub=chrome@ws://...` connects to a remote Playwright server.
- **Proxies:** the `Cp*` proxies keep their constructors, so generated page objects do not change. Inside they use `Locator`, and they offer `expect()`, `expectInput()`, `expectSelected()` and `expectRows()`.
- **Deleted:**
  - the `MyChromeDriver` family, `ChromeExtender` and the screenshot helpers (Playwright screenshots work everywhere);
  - the `fontconfig` workaround;
  - the frame, window, alert, `timed`, `verify*` and `driver()` APIs.

**Bugs fixed while porting:**

- `CpWindow.close()` used a selector without the class dot.
- `CpAceEditor` built its javascript by quoting the value itself; it now passes it as an argument.
- `AbstractCpPage.waitUntilPageUrlContains` passed the 250 ms poll interval as a timeout in seconds.

**Strict locators:**

- `ITMaxGraphPanel.arrangingReportsWhereEverythingEndedUp` matched two log lines. Selenium took the first one silently; the test now asserts both, which is what it means.
- No other strictness failure appeared in DomUI. In mgmtweb more are to be expected.

**Deprecated waits:** kept during this step by decision 3, and removed in the cleanup below.

**CI:** no change is needed: the tests install their own browser (item 1). Items 2-4 are optional improvements, not part of the migration.

1. **Browser install: solved in DomUI, no CI step needed.** By default `Playwright.create()` downloads **all** browsers on first use: chromium, its headless shell, firefox and webkit, about 1.3 GB. It does this inside the test fork, and its progress output corrupts Surefire's stdout channel ("Corrupted STDOUT by directly writing to native stream"). `WebDriverConnector` now does what Playwright's CLI does itself: it starts Playwright with `PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD=1` and runs `install <browser>` for the one browser `webdriver.hub` asks for, with the output captured.
   - Verified with an empty cache: only chromium, its headless shell and ffmpeg (about 700 MB) are installed, and Surefire no longer warns.
   - A machine that installs the browser another way sets `PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD` in the environment, and the test then uses what is there.
   - A new runner may need the OS libraries Chromium needs (`playwright install-deps chromium`, which needs root). The self-hosted `uitest` runner already runs Chrome, so it probably has them.
2. **Optional: cache the browser on GitHub-hosted runners.** DomUI's `.github/workflows/build.yml` runs the demo ITs on `ubuntu-latest`, which starts empty every time. Cache `~/.cache/ms-playwright`, keyed on the Playwright version; otherwise each build downloads about 700 MB. The self-hosted `uitest` runner keeps its home directory, so there the download happens once per Playwright version (`full_build.yml`, and `create-test6.yml` for the `RT*` tests).
3. **Screenshot location:** `AbstractUITest` writes its end-of-test screenshots to `target/test-screenshots`; the failure rule writes them to `target/failsafe-reports`.
4. **Optional, failed-test output:** upload the screenshots (`ui/mgmtweb/target/failsafe-reports/*.png`, `ui/mgmtweb/target/test-screenshots/`) as artifacts of `full_build.yml`; today a failure there leaves nothing to look at. Upload traces too, if tracing is added later.

**Open issue: Jetty stopped once.**

- **What happened:** in the very first run, the demo's Jetty stopped about 30 s into the tests, and 59 tests failed with `ERR_CONNECTION_REFUSED`.
- **What was checked:** a repeat run that again had to download Chromium ran fine, so the download alone is not the cause.
- **Possible cause:** a second build on the same machine. The demo's `stop-jetty` uses a fixed stop port (8089) and key, so a concurrent build's `stop-jetty` stops this one's Jetty. This is not verified.
- **If it happens again, investigate further:**
  - look for concurrent builds;
  - get a thread dump or a `-X` log of the Maven JVM around the stop;
  - consider giving `jetty.http.port` and `jetty.http.stopport` free per-build values (for example via `build-helper:reserve-network-port`).

## Step 3 result (2026-12-07)

**Portal poms:**

- The root pom manages `to.etc.domui.playwright` instead of `to.etc.domui.selenium`, and gson goes from 2.9.0 to 2.15.0, which Playwright needs. gson 2.15.0 brings `error_prone_annotations` 2.50.0, which conflicts with log4j's 2.38.0; it is excluded on the managed gson entry, the same way the root pom already excludes it twice. The whole reactor passes the convergence check.
- The dependency is removed from `portalcore`, `ui/sharedui` and `ui/mgmtui`, which never used it. In `ui/mgmtweb` it is now test scope, so Playwright (and before it, Selenium) is no longer packed into the WAR.

**mgmtweb tests:** all 39 files with Selenium code are ported:

- `WebElement` became `Locator`, and the cached-element fields are gone.
- Actions go through the connector. Assertions on what the page shows use `expect()`.
- Frame switching is gone: `PODefCommentEditor.commentText()` is a locator inside the iframe.
- `AceEditorHelper` works on a `Locator`.
- `AbstractUITest` reports the dialogs recorded during a test instead of probing for open alerts.

**DomUI changes this step needed:**

- **Lookup typing:** an input with an onLookupTyping listener (for example `PasswordComponent`) sends what was typed 500 ms after the last key, in a request with `global: false`. That request never shows the busy overlay, so `waitForIdle()` cannot see it. `type()` now recognises such an input by its `onkeyup` handler and waits for DomUI's reply counter. Under Selenium every test had to remember `waitAnswer()` for this.
- **Screen waits:** `waitScreenNotPresent()` returned as soon as the old screen's body was gone, before the new screen existed. It now also waits for the new DomUI body and for idle, and `waitScreen()` waits for idle.
- **Combos:** combo proxies find their `<select>` both when the selector points at the select and when it points at a container (`descendant-or-self::select`). Several page objects pointed at the select itself and only worked through the removed `getSelect()`.
- **Browser install:** see the CI section below.

**What the Selenium tests silently skipped:** these surfaced because Playwright waits for an element to be actionable, where Selenium did nothing.

- `ITProcessLevelEditPage` filtered on an `active` combo that the page no longer has. `setValue` found no options and did nothing. The line is removed.
- `ITOrganisationManagement` typed into the `shortName` input, which is read-only without the `ORG_ORGANISATION_SHORTNAME` right. `sendKeys` did nothing. The lines are removed.

**Strict-locator findings:**

- `.ui-lui-selected-ro` (organisation and office), now scoped by the test id.
- `.ptl-password-error-msg`, with one div per suggestion; it now uses the container `pass_message`.
- The comment reply button: random definitions collect comments from earlier runs, so the button is now scoped to the comment the test created.
- A comment's text located with `//div[contains(text(),…)]`: the editor may wrap the text, so it now uses `getByText`.

**Test results:**

- **First full mgmtweb run:** 482 tests, 12 failures, 4 errors, 87 skipped. The local `fw_junit` database had to be recreated first, because it carried a migration from another branch.
- **After the fixes above:** 482 tests, **0 failures, 0 errors**, 83 skipped (self-skipping tests that depend on the random test data), in 10 minutes.
- **DomUI demo after the DomUI changes of this step:** 76 tests, 0 failures, 17 ignored.

## Cleanup result: the deprecated waits are gone

Decision 3 is carried out: no explicit wait is left in the API or in its callers.

**Removed from the framework:**

- `WebDriverConnector`: `wait`, `waitForElementVisible`, `notPresent`, `waitMultiplePresent`, `findElement(s)`, `getElement`, `assertTrue/False/Equals`;
- `WebDriverConnector.waitAnswer`;
- `WebDriverCommandBuilder`: `present`, `clickable`, `visible`, `invisible`. A builder without an action now throws, instead of silently doing nothing;
- `waitTillPresent`, `waitForElementVisible` and `waitForElementInvisible` on the proxies;
- `AbstractCpComboComponent.selectDropdownIndex`.

**`waitAnswer` went too.** Every action through the connector or a `Cp*` proxy already waits for DomUI's round trip, and `type()` handles lookup typing. The keep-alive ping also counts as a reply, so `waitAnswer` could even return too early.

**What is left:**

- `waitForIdle()`, for raw Playwright actions such as the maxGraph mouse operations;
- the navigation waits: `waitScreen`, `waitScreenNotPresent`, `waitUrl` and `waitNewPage`;
- `AbstractCpPage.waitScreen()`, the non-deprecated replacement for the page's `waitTillPresent()`, after an action that navigates.

**mgmtweb, about 460 call sites converted:**

- a wait before an action was deleted;
- a wait followed by a one-shot read and an assertion became a retrying `expect()`;
- `waitAnswer(() -> x)` became `x`.

**Two tests had relied on `waitAnswer` by accident:**

- `ITDefDetailPage`: a click navigates to the editor, and the test then read the URL once. It now waits for the editor with `PODefEditPage.waitScreen()`.
- `ITManagePendingUsers`: the read-only radio group's visible text is only the selected label, but `hasText` compares the whole text. The test now checks the selected button with `expectButton(Registered).isChecked()`.

**Also removed:** two `Thread.sleep(500)` calls and leftover debug output in `ITUserEditPage`.

**Test results:**

- **mgmtweb:** 482 tests. The full run gave 3 failures, the two tests above; after the fix, those classes pass (257 tests, 0 failures).
- **DomUI demo:** 76 tests, 0 failures, 17 ignored.

**Still open:** the `Thread.sleep(100)` polls for the 2FA code file in `AbstractUITest` and `AbstractLoginUITest`. They wait for a file the server writes, not for the page, so they are outside this cleanup.

## Before the PR: failure output, CI and speed (2026-12-07)

**Trace on failure.** `WebDriverConnector` records a Playwright trace (screenshots and DOM snapshots) of every test's browser context. `JUnitTestCompletedRule` saves it as `<Class>_<method>-trace.zip` next to the failure screenshot; a passing test's trace is discarded when its context is reset.

- The test property `webdriver.trace` is `failure` (the default) or `off`.
- Cost: about 12% test time. Measured: demo 28.1 → 31.6 s; `ITDefDetailPage` 1.21 → 1.35 s per test.
- Verified with a deliberately broken demo test: the trace was saved (490 KB) next to the screenshot.

**CI:**

- Both workflows upload the failure screenshots and traces as the `ui-test-failures` artifact (7 days). The Portal's `full_build.yml` uploaded nothing before. It also uploads mgmtweb's `target/test-screenshots` (the end-of-test "issue-detected" screenshots).
- DomUI's `build.yml` caches `~/.cache/ms-playwright`, keyed on the root pom (which holds the Playwright version).

**`ITDefDetailPage` speed.** `addComment_onlySkarpUserCanSetPrivateType` tested an absent radio button by trying to click it and catching the failure. So every run waited out the 30 s action timeout: 92 s of the class's 277 s. It now asserts `expectButton(PRIVATE).hasCount(0)`.

- The rest is about 1.2 s per test: a new browser context, a page load and test data. Logging in costs nothing, because the signature goes in the URL.
- Sharing contexts between tests would give up their isolation, so that is left as it is.

**Removed:** the unused JUnit category markers in `to.etc.puzzler`. `GroupUsesDatabase` stays, because two tests use it.

## Rename (2026-12-07)

The rename that decision 1 put off. It is a separate PR, with no other code changes.

- **Package:** `to.etc.domui.webdriver.*` becomes `to.etc.domui.playwright.*`, which matches the module name.
- **Classes:**
  - `WebDriverConnector` → `PlaywrightConnector`;
  - `AbstractWebDriverTest`, `AbstractSinglePageWebDriverTest`, `AbstractWebDriverTestBase` → `AbstractPlaywrightTest`, `AbstractSinglePagePlaywrightTest`, `AbstractPlaywrightTestBase`;
  - `WebDriverCommandBuilder` → `PlaywrightCommandBuilder`;
  - `cleanupWebDriver()` → `cleanupConnector()`.
- **Kept:** `wd()` (about 2300 calls), the `Cp*` proxies, and `IWdUrlCalculator`.
- **The PO generator** (`to.etc.domui.uitest.pogenerator`) writes the new package and connector into the code it generates.
- **Test properties:**
  - `webdriver.url`, `.hub`, `.waittimeout` and `.asserttimeout` become `playwright.url`, `playwright.browser`, `playwright.waittimeout` and `playwright.asserttimeout`. `hub` becomes `browser`, because its value is the browser (`chrome[@endpoint]`).
  - `webdriver.trace` (new in this project) is now `playwright.trace`.
  - `domui.webdriver.html` becomes `playwright.html`.
- **Server flag:** `domui.selenium` becomes `domui.browsertest`. It is not `domui.uitest`, which would be confused with the existing `domui.testui` (test mode: test ids and test logins).
- **Old names:** they still work for now; the connector and `DomApplication` log a deprecation warning. The poms, CI and docs use the new names. **To do:** remove the fallback once local setups have moved, a few months after this is merged.

## Decisions

Taken 2026-12-07.

1. **Names:** keep the Java names (`to.etc.domui.webdriver.*`, `WebDriverConnector`, `AbstractWebDriverTest`, `Cp*`) while the engine is swapped. Only the module artifact is renamed. The class rename follows in a separate PR.
2. **Keys:** a small enum of our own, mapped to Playwright key names. This was not asked; it is the recommended default.
3. **Explicit waits:** kept as thin wrappers marked `@Deprecated` during the migration, but **removed by the end of this project**. Every class (DomUI, the demo, mgmtweb) must end up on proper Playwright code: auto-waiting actions, retrying assertions, no polling. Step 3 therefore ends with a cleanup phase that deletes the deprecated API.
4. **Browser:** Playwright's own pinned Chromium, configurable. CI and developers install it once per Playwright version.
5. **Configuration keys:** keep `webdriver.*` for now. This was not asked; it goes with decision 1.
6. **Step 2 extras:**
   - **Retrying assertions:** yes. `verify*` and the page-object assertions are built on `assertThat(locator)`.
   - **Tracing on failure:** not now.
   - **JUnit 5 lifecycle extension:** not now. The JUnit 5 isolation gap (section 1) therefore stays for the moment.
