# Migrating from One UI 8 to One UI 9

For apps moving from `io.github.tribalfs:oneui-design:0.9.x+oneui8` to `0.10.0+oneui9` or newer.

- **[Part A](#part-a-build-and-behave-correctly)** gets the app building and behaving correctly. You can ship after it.
- **[Part B](#part-b-adopt-one-ui-9)** moves screens to the One UI 9 patterns: floating bars, bottom search, content scrolling behind the bars.

In One UI 9 the app bar, tabs, search and bottom bars **float over the content**. In One UI 8 they sat above or below it. Most of the changes follow from that.

**Contents**

- [Before you start](#before-you-start)
- Part A: [1 Toolchain](#1-toolchain) · [2 Dependencies](#2-dependencies) · [3 Theme and resources](#3-theme-and-resources) · [4 Layout XML](#4-layout-xml) · [5 Kotlin and Java](#5-kotlin-and-java) · [6 Compiles, but behaves differently](#6-compiles-but-behaves-differently) · [7 Lint](#7-lint)
- Part B: [8 Floating scroll](#8-floating-scroll) · [9 Bottom clearance](#9-bottom-clearance) · [10 Floating bars and FAB](#10-floating-bars-and-fab) · [11 Search](#11-search) · [12 Tabs and navigation](#12-tabs-and-navigation) · [13 Extras](#13-extras)
- [Checklist](#checklist)

## Before you start

**1. Update to `0.9.20+oneui8` first and clear its deprecation warnings.** One UI 9 removes everything One UI 8 had deprecated, and the replacements already exist in `0.9.20`. You can move the [selection and index delegates](#selection-and-index-delegates), `QrImageView` and `QrEncoder` while the app still builds.

**2. List what you have to change.** Run this in your app's repository. It prints each use of a removed or renamed name:

```sh
git grep -nE 'layout_location="footer"|showSwitchBar|\.switchBar\b|[mM]ainRoundedCorners|[eE]dgeInsetHorizontal|minSideMargin|MarginsTabLayout|widget\.QRImageView|QREncoder|[iI]mmersiveScroll|configureImmBottomPadding|MarginProvider|MARGIN_PROVIDER|configureAdaptiveMargin|SideMarginParams|setNavRailContent|ignoreOnNavRailMode|DrawerWidthProvider|DRAWER_WIDTH_PROVIDER|(Left|Right)Anchored|delegates\.(MultiSelector|SectionIndexer|SemSectionIndexer|ViewYTranslator|AppBarAwareYTranslator)|translateYWithAppBar|ktx\.(doOnLongPressMultiSelection|MultiSelectionState)|isInMultiWindowModeCompat|OnAppbarOffsetListener|OnCollapsingToolbarOffsetListener|OnBottomOffsetChangedListener|applyAnimation\(|DataStorePreferenceFragment|QrScan|QrCodeScannerView|layoutLocation|TabTextStyle|MoreMenuDialog|RadioOItemDivider' -- '*.kt' '*.java' '*.xml'
```

---

# Part A: build and behave correctly

## 1. Toolchain

| | One UI 8 (`0.9.20`) | One UI 9 (`0.10.0`) |
|---|---|---|
| JDK, `jvmTarget`, `compileOptions` | 21 | **24** |
| Gradle | | 8.14 or newer (the first version that runs on JDK 24) |
| `compileSdk` | 37 | 37 |
| `minSdk` | 24 | 24 |

`0.10.0+oneui9` itself is built with Gradle 9.9.0, Android Gradle Plugin 9.5.1 and Kotlin 2.4.21. Older versions haven't been tested.

`jvmTarget` must be 24, not only the JDK. The library is compiled to Java 24 and most of its KTX functions are `inline`, and Kotlin can't inline them into code with a lower target.

```kotlin
android {
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_24
        targetCompatibility = JavaVersion.VERSION_24
    }
}
kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_24) }
}
```

If your project has a `gradle/gradle-daemon-jvm.properties`, set `toolchainVersion=24` there too. It overrides `JAVA_HOME`, so an old value keeps Gradle on the old JDK.

## 2. Dependencies

```diff
- implementation("io.github.tribalfs:oneui-design:0.9.20+oneui8")
+ implementation("io.github.tribalfs:oneui-design:0.10.0+oneui9")
```

The library brings the matching SESL modules with it. If you also declare them yourself:

- Move **all** of them to `sesl9`. Never mix `sesl8` and `sesl9`. The tested set is in [`gradle/libs.versions.toml`](gradle/libs.versions.toml).
- **Remove `sesl.androidx.core:core-ktx`.** Its functions are now in `sesl.androidx.core:core`. Keep your exclusion of the original `androidx.core:core-ktx`.
- **`slidingpanelayout` no longer comes with the library.** If you use `SlidingPaneLayout`, declare it:
  `implementation("sesl.androidx.slidingpanelayout:slidingpanelayout:1.2.0+1.0.2-sesl9+rev0")`

### QR scanner

The library no longer brings in ML Kit and CameraX. If you use `QrScanActivity`, `QrScanContract` or `QrCodeScannerView`, add them:

```kotlin
val cameraX = "1.6.2"
implementation("com.google.mlkit:barcode-scanning:17.3.0")
implementation("androidx.camera:camera-core:$cameraX")
implementation("androidx.camera:camera-camera2:$cameraX")
implementation("androidx.camera:camera-lifecycle:$cameraX")
implementation("androidx.camera:camera-view:$cameraX")
```

- Use `barcode-scanning`, not `barcode-scanning-common` alone, and don't combine it with the Play services version.
- If you don't scan, delete any `exclude` rules you had added to keep ML Kit out. Generating QR codes needs none of these.

## 3. Theme and resources

### `theming-meta` property IDs

If your theme metadata has `<Property>` entries, check each `UID`. The part before the first `-` must be **your own**. If another package owns it, current One UI 9 firmware ignores the whole file and the app loses its palette colors. IDs copied from the One UI 8 sample or from a Samsung app (`13-…`, `16-…`, `21-…`, `62-…`, `998-…`) are affected.

```diff
- <Property DestAttribName="oui_des_fab_bg_tint_color" UID="13-5-5"  ValueRef="1-8-1"  … />
+ <Property DestAttribName="oui_des_fab_bg_tint_color" UID="myapp-1" ValueRef="13-5-5" … />
```

Renaming a `UID` can change the color, because Samsung's own ID may have had its own palette entry. If it does, put the **old `UID` in `ValueRef`**, as above. Only the `UID` is checked for ownership.

`TargetPackageName` must also equal the final application ID, including any `applicationIdSuffix`.

### System bars

`OneUITheme` now has transparent status and navigation bars and `adjustResize`. `ToolbarLayout` handles the insets. An activity **without** a `ToolbarLayout` has to apply them itself, or its content goes under the bars.

### Renamed and removed styles

| One UI 8 | One UI 9 |
|---|---|
| `TabTextStyle` | `OneUI.RoundedTabTextStyle` |
| `MoreMenuDialogStyle`, `MoreMenuDialogSlideLeft`, `MoreMenuDialogSlideRight` | `OneUI.` + the same name |
| `OneUI.RadioOItemDividerStyle` | `OneUI.RadioItemDividerStyle` |
| `OneUI.Drawer.Category.Count` | Removed; use [drawer badges](#12-tabs-and-navigation) |

## 4. Layout XML

| One UI 8 | One UI 9 |
|---|---|
| `app:layout_location="footer"` | `bottom_floating`, or `bottom_floating_blur` for blur. It now overlays the content, so also do [Bottom clearance](#9-bottom-clearance) |
| `app:showSwitchBar`, `toolbarLayout.switchBar` | Put a `SeslSwitchBar` at the top of your content, or use `SwitchBarPreference` |
| `app:mainRoundedCorners`, `app:edgeInsetHorizontal` | Removed. `none` needs no replacement. Otherwise round the content itself, as below |
| `MarginsTabLayout` | `RoundedTabLayout`, `PillarTabLayout`, or a plain `TabLayout` |
| `app:minSideMargin` on `BottomTabLayout` | Removed. `app:maxVisibleTabs` (3 to 5, default 4) sets how many tabs show |
| `dev.oneuiproject.oneui.widget.QRImageView` | `dev.oneuiproject.oneui.qr.widget.QrImageView` |

**Rounded content.** `ToolbarLayout` no longer rounds or insets its content. Let the list do it:

```xml
<dev.oneuiproject.oneui.widget.RoundedRecyclerView
    android:id="@+id/recycler_view"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:background="?android:colorBackground"
    android:clipToPadding="false"
    android:paddingHorizontal="10dp"
    android:scrollbarStyle="outsideOverlay"
    app:fillHorizontalPadding="true" />
```

For other content use `RoundedNestedScrollView`, `RoundedFrameLayout` and the other `Rounded*` containers.

## 5. Kotlin and Java

### App bar and layout

| Removed | Use instead |
|---|---|
| `isImmersiveScroll`, `activateImmersiveScroll()`, `navArgImmersiveScroll` | Delete. Bars float and hide on scroll by default once the list is bound; see [Floating scroll](#8-floating-scroll) |
| `AppBarLayout.seslActivateImmersiveScroll()` and the other SESL immersive APIs | Delete, as above |
| `configureImmBottomPadding()`, `addOnBottomOffsetChangedListener()` | [Bottom clearance](#9-bottom-clearance) |
| `addOnAppbarOffsetListener { ratio -> }` | `addOnAppBarOffsetChangedListener(owner) { appBar, verticalOffset, ratio -> }` ([note](#app-bar-ratio-in-0100)) |
| `mainRoundedCorners`, `setEdgeInsetHorizontal()` | [Rounded content](#4-layout-xml) |
| `setAdaptiveMarginProvider { SideMarginParams(px, …) }` | `setSideInsetStrategy { context, parentWidth -> px }` |
| `AdaptiveCoordinatorLayout.configureAdaptiveMargin(provider, view)` | `setSideInsetStrategy(strategy, view)` |
| `MARGIN_PROVIDER_ADP_DEFAULT`, `MARGIN_PROVIDER_ZERO` | `DEFAULT_SIDE_INSET_STRATEGY`, `ZERO_SIDE_INSET_STRATEGY` |

### Drawer

| Removed | Use instead |
|---|---|
| `setNavRailContentMinSideMargin()`, `setNavRailContentPreferredWidth()` | `setSideInsetStrategy()` |
| `setNavRailContentPaneResizeOff()` | No replacement; the content pane always resizes |
| `setDrawerOpen(open, animate, ignoreOnNavRailMode = true)` | `if (!isLargeScreenMode) setDrawerOpen(open, animate)` |
| `setDrawerWidthProvider()`, `DEFAULT_DRAWER_WIDTH_PROVIDER` | `setDrawerWidthStrategy()`, `DEFAULT_DRAWER_WIDTH_STRATEGY` |

### Centering an empty view

```diff
- class ItemsFragment : Fragment(R.layout.fragment_items),
-     ViewYTranslator by AppBarAwareYTranslator() {
-     override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
-         binding.noItemView.translateYWithAppBar(toolbarLayout.appBarLayout, viewLifecycleOwner)
-     }
+ class ItemsFragment : AbsFloatingScrollFragment(R.layout.fragment_items) {
+     override fun getAppBarTranslationViews() = setOf(binding.noItemView)
+     override fun getScrollingView() = binding.recyclerView
  }
```

This needs the host activity from [Floating scroll](#8-floating-scroll). Call `rebindYTranslation()` if the views change later.

### Selection and index delegates

`delegates.MultiSelectorDelegate`, `delegates.SectionIndexerDelegate` and their interfaces are gone. The classes with the same names in `dev.oneuiproject.oneui.recyclerview.util` replace them, but changing the import isn't enough:

| `delegates` (removed) | `recyclerview.util` |
|---|---|
| `configure(recyclerView, payload, selectionId, onAllSelectorStateChanged)` | `configureWith(recyclerView)`; the rest are constructor parameters |
| `isSelectable: (viewType) -> Boolean` | `isSelectable: (RecyclerView, AdapterItem) -> Boolean`. The item's view can be null and its ID `NO_ID` |
| `selectionId: (position) -> T?` | `getSelectionId: (RecyclerView, AdapterItem) -> SID` |
| `onToggleActionMode(on, Array<T>?)` | `toggleActionMode(on, Set<SID>?)` |
| `onToggleItem(id, position)` | `toggleItem(id, position)` |
| `getSelectedIds(): ScatterSet<T>` | `getSelectedIds(): Set<SID>` |
| `SectionIndexerDelegate(context, labelExtractor)` | `SectionIndexerDelegate(labelExtractor)` |

```diff
- import dev.oneuiproject.oneui.delegates.MultiSelector
- import dev.oneuiproject.oneui.delegates.MultiSelectorDelegate
+ import dev.oneuiproject.oneui.recyclerview.util.MultiSelector
+ import dev.oneuiproject.oneui.recyclerview.util.MultiSelectorDelegate

- class ItemsAdapter : ListAdapter<Item, ItemVH>(DIFF),
-     MultiSelector<Long> by MultiSelectorDelegate(isSelectable = { viewType -> viewType == ITEM })
+ class ItemsAdapter(
+     onAllSelectorStateChanged: (AllSelectorState) -> Unit,
+     onBlockActionMode: () -> Unit,
+ ) : ListAdapter<Item, ItemVH>(DIFF),
+     MultiSelector<Long> by MultiSelectorDelegate(
+         onAllSelectorStateChanged = onAllSelectorStateChanged,
+         onBlockActionMode = onBlockActionMode,
+         isSelectable = { rv, item -> rv.adapter!!.getItemViewType(item.position) == ITEM },
+         selectionChangePayload = Payload.SELECTION_MODE,
+     )

- adapter.configure(recyclerView, Payload.SELECTION_MODE) { state -> toolbarLayout.updateAllSelector(state) }
+ adapter = ItemsAdapter(
+     onAllSelectorStateChanged = { toolbarLayout.updateAllSelector(it) },
+     onBlockActionMode = { launchActionMode() },   // S Pen or mouse block selection started
+ )
+ recyclerView.adapter = adapter
+ adapter.configureWith(recyclerView)
```

For a list with both features, `IndexedSelectableListAdapter` replaces the two delegates.

`ktx.doOnLongPressMultiSelection(onItemSelected, onStateChanged)` is now `recyclerview.ktx.doOnLongPressMultiSelection(onStarted, onItemSelected, onEnded)`, and `MultiSelectionState` is gone.

### DataStore preferences

`onCreatePreferences` is now `final`, because the stored values load asynchronously first. Do all preference setup in `onCreatePreferencesLoaded`, including what you had in `onCreate` or `onViewCreated`. Before it runs, `findPreference()` returns null.

```diff
  class SettingsFragment : DataStorePreferenceFragment() {
-     override fun getDataStore() = SettingsDataStore(repo.dataStore)
+     private val store by lazy { SettingsDataStore(repo.dataStore) }
+     override fun getDataStore() = store

-     override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
-         super.onCreatePreferences(savedInstanceState, rootKey)
-         setPreferencesFromResource(R.xml.settings, rootKey)
-     }
-     override fun onCreate(savedInstanceState: Bundle?) {
-         super.onCreate(savedInstanceState)
-         initPreferences()
-     }
+     override fun onCreatePreferencesLoaded(savedInstanceState: Bundle?, rootKey: String?) {
+         setPreferencesFromResource(R.xml.settings, rootKey)
+         initPreferences()
+     }
  }
```

- The fragment closes the wrapper, so give each fragment its own. The underlying `DataStore` can be shared.
- **The host activity must implement `ToolbarLayoutHost`**; see [below](#6-compiles-but-behaves-differently).

### Other renames

| Removed | Use instead |
|---|---|
| `PopOverOptions.topLeftAnchored`, `…RightAnchored`, and the center and bottom ones | `topStartAnchored`, `…EndAnchored` |
| `Activity.isInMultiWindowModeCompat` | `isInMultiWindowMode` |
| `BottomTabLayout.applyAnimation(show)` | `show()`, `hide()` |
| `qr.QREncoder` | `qr.utils.QrEncoder` |
| `ProgressDialog(context, theme, coroutineScope)` | `ProgressDialog(context, theme)` |

## 6. Compiles, but behaves differently

The compiler won't point these out.

### Crashes

- **`DataStorePreferenceFragment` and `AbsFloatingScrollFragment` throw a `ClassCastException`** unless their activity implements `FloatingScrollDelegate.ToolbarLayoutHost`. Extend `AbsFloatingScrollActivity`, or add the interface:

  ```kotlin
  class SettingsActivity : AppCompatActivity(), FloatingScrollDelegate.ToolbarLayoutHost {
      override fun getLayout(): ToolbarLayout = binding.toolbarLayout
  }
  ```

### Views in the wrong place

- **`ToolbarLayoutParams.layoutLocation` numbers changed.** XML is safe, since it uses names. Numbers in code are not:

  | Location | One UI 8 | One UI 9 |
  |---|---|---|
  | `main_content`, `appbar_header` | 0, 1 | unchanged |
  | `footer` → `bottom_floating` | 2 | 4 (2 is now `top_floating`) |
  | `root` | 3 | 6 |
  | `drawer_header` | 4 | 101 |
  | `drawer_panel` | 5 | 102 (`DrawerLayout.DRAWER_PANEL`) |
  | `root_bounded` | 6 | 7 |

- **`ToolbarLayout` is a `FrameLayout`**, not a `LinearLayout`. Weights are gone, and a child added in code without layout params is now `match_parent` high.
- **Content runs under the bottom bar and navigation bar** until you do [Bottom clearance](#9-bottom-clearance).

### Leaks

- App-bar offset and bottom listeners are now held **strongly**; they were weak references. Pass a lifecycle owner, or remove them yourself.

### App-bar ratio in 0.10.0

- In `0.10.0+oneui9`, the `ratio` passed to `OnAppBarOffsetChangedListener` is 1 too high: 2 when expanded, 1 when collapsed. Later versions go from 1 to 0, as in One UI 8. This works in every version:

  ```kotlin
  val ratio = (1f + verticalOffset / appBar.totalScrollRange.toFloat()).coerceIn(0f, 1f)
  ```

### Different defaults

| | One UI 8 | One UI 9 |
|---|---|---|
| `BottomTabLayout.show()`, `hide()` | Animated | Not animated; pass `animate = true` |
| Fast scroller with `enableCoreSeslFeatures()` | Always available | Only while the app bar is hidden; pass `showFastScrollerOnlyOnHiddenAppBar = false`. The scroll bar is hidden while the fast scroller is on |
| Side margins on wide windows | 5%, 12.5% or 25% of the width | Content up to 860dp wide, centered |
| Drawer width | 40% of the window, up to 318dp or 378dp | 300dp |
| Pop-over size | 360 × 731dp | 400 × 909dp |

`enableCoreSeslFeatures()` also has new parameters in the middle. Use named arguments.

## 7. Lint

The library's lint rules run in your app. These new ones are errors:

| ID | Means |
|---|---|
| `MissingQrScannerDependency` (fatal, also stops release builds) | [Add ML Kit and CameraX](#qr-scanner) |
| `DataStorePreferenceMigration` | Move setup to [`onCreatePreferencesLoaded`](#datastore-preferences) |
| `AutoClearedBindingOnDestroyView` | An `autoCleared` binding is used in `onDestroyView`, when it's already cleared |
| `ViewStubCastTypeMismatch` | `asInflated<T>()` doesn't match the stub's layout |

Fix them instead of suppressing them. The new warnings (`UseTabPagerMediator`, `UseToolbarLayoutSetExpanded`, `UseAsInflatedKtx`) and hints (`ExtendAbsFloatingScroll…`) point to Part B.

---

# Part B: adopt One UI 9

The [sample app](sample-app/src/main) uses everything below.

## 8. Floating scroll

Binding a screen's list to the `ToolbarLayout` turns on the One UI 9 scrolling: bars that hide as you scroll, blur behind them, and the right position for the Go-to-top button and fast scroller.

**Activity:**

```diff
- class ProfileActivity : AppCompatActivity() {
+ class ProfileActivity : AbsFloatingScrollActivity() {
+     override fun getLayout() = binding.toolbarLayout
+     override fun getScrollingView() = binding.nestedScrollView   // null if fragments provide it
```

Initialize the binding before `setContentView()`, which binds the scrolling view.

**Fragment** (its activity must be a `ToolbarLayoutHost`):

```diff
- class ItemsFragment : Fragment(R.layout.fragment_items) {
+ class ItemsFragment : AbsFloatingScrollFragment(R.layout.fragment_items) {
+     override fun getScrollingView(): SeslScrollable =
+         if (showingEmptyView) binding.emptyScrollView else binding.recyclerView
```

- **Call `rebindFloatingScrollView()`** after swapping the list for an empty or loading view.
- **Return the real scrolling view**: a `RecyclerView` or `NestedScrollView`, never a `ViewPager2`. A fragment that only hosts a pager returns `null`, and each page provides its own.
- If you can't change the base class, call `toolbarLayout.bindScrollable(recyclerView)`.
- Delete your own Go-to-top and fast-scroller bottom offsets. The layout sets them.
- **Short screens:** if the app bar hides although the content of a `NestedScrollView` fits on the screen, check the layout inside it. When it has only one child, the content always counts as too long. Give it a second one, such as a 0dp `Space` at the end:

  ```xml
  <androidx.core.widget.NestedScrollView …>
      <LinearLayout android:orientation="vertical" …>
          <!-- your content -->
          <Space android:layout_width="match_parent" android:layout_height="0dp" />
      </LinearLayout>
  </androidx.core.widget.NestedScrollView>
  ```

## 9. Bottom clearance

Bottom bars, the search bar and the navigation bar now cover the end of the content. Choose **one** of these for each list; using both leaves a double gap.

```kotlin
// Simple: the layout pads the scrolling view.
override fun autoApplyBottomPadding() = true
```

```kotlin
// Or size a footer row yourself, which keeps the row background under the bars.
override fun onBottomOcclusionChanged(bottomOcclusion: Int, navBarInset: Int, ablCurrentHeight: Int) {
    adapter.footerHeight = bottomOcclusion + 10.dpToPx(resources)
}
```

Content fixed to the bottom of a screen, such as a panel of options below the list, needs clearance too:

```kotlin
override fun onBottomOcclusionChanged(bottomOcclusion: Int, navBarInset: Int, ablCurrentHeight: Int) {
    view?.updatePadding(bottom = bottomOcclusion)
}
```

Outside a floating scroll host, use `toolbarLayout.addOnBottomOcclusionChangedListener(owner) { occlusion, navBarInset, appBarHeight -> }`.

## 10. Floating bars and FAB

**Top tabs** move out of the fragment and into the `ToolbarLayout`:

```xml
<dev.oneuiproject.oneui.widget.RoundedTabLayout
    android:id="@+id/tabs"
    android:layout_width="match_parent"
    android:layout_height="wrap_content"
    app:layout_location="top_floating_blur"
    app:tabGravity="fill" />
```

On wide windows the tabs span the full width while the content is inset. Set `app:resizeTopFloating="true"` on the `ToolbarLayout` to line them up.

**Bottom tabs:**

```diff
  <dev.oneuiproject.oneui.widget.BottomTabLayout
      android:id="@+id/bottom_tabs"
+     style="@style/OneUI.FloatingTabLayoutStyle"
      android:layout_width="match_parent"
      android:layout_height="wrap_content"
-     app:layout_location="footer"
+     app:layout_location="bottom_floating_blur"
      app:menu="@menu/bottom_tabs" />
```

**`BottomNavigationView`:** use `app:layout_location="bottom_floating"` with `style="?bottomNavigationFloatingTextIconStyle"`.

**Width:** bottom content wraps, even with `match_parent`. Add `app:layout_fillFloatingWidth="true"` to stretch it.

**FAB:** put it in a `FloatingBottomLayout`, so it moves with the other floating bars:

```xml
<com.google.android.material.oneui.floatingactioncontainer.FloatingBottomLayout
    android:id="@+id/fab_container"
    android:layout_width="wrap_content"
    android:layout_height="wrap_content"
    android:layout_gravity="bottom|end"
    app:bindToScrollable="true"
    app:layout_location="root_bounded"
    app:showFloatingItemBackground="false">

    <com.google.android.material.floatingactionbutton.FloatingActionButton
        android:id="@+id/fab"
        android:layout_width="wrap_content"
        android:layout_height="wrap_content"
        android:contentDescription="@string/add"
        app:layout_behavior="@null" />
</com.google.android.material.oneui.floatingactioncontainer.FloatingBottomLayout>
```

Keep it above the bottom bar by setting its bottom margin in `onBottomOcclusionChanged`.

## 11. Search

`startSearchMode()` keeps its signature, but the search field now opens **at the bottom**, above the keyboard.

- Remove search views you had put in the toolbar or its menu.
- Add a search button that is always visible, where search is a main action. Tapping it starts search mode:

  ```kotlin
  override fun onResume() {
      super.onResume()
      toolbarLayout.showHomeSearchView(searchModeListener)
  }
  ```

  Don't animate or focus it yourself. `hideHomeSearchView()` removes it.
- For voice search, call `searchView.setSearchableInfoFrom(activity)` in `onSearchModeToggle` when it becomes active.

**Selection mode** keeps its API. To restore it after the activity is recreated, start it in `view.post { … }`. Called directly in `onViewCreated`, it runs before the toolbar is laid out and the bar doesn't appear.

## 12. Tabs and navigation

**Tabs with `ViewPager2`.** `synchronizeAppBar` keeps the app bar's state separately for each page:

```kotlin
TabPagerMediator(viewLifecycleOwner, tabs, binding.pager) { tab, position ->
    tab.text = titles[position]
}.synchronizeAppBar(toolbarLayout, childFragmentManager, viewModel.savedStateHandle)
```

The pager needs an `android:id`, and its adapter stable item IDs.

**Jetpack Navigation.** `setupNavigation()` now also restores the app bar for each destination, ends selection and search mode, and changes the title when the new screen appears. Remove code that did this from an `OnDestinationChangedListener`, including `setExpanded()` calls.

```kotlin
drawerLayout.setupNavigation(navigationView, navHostFragment)
drawerLayout.setupNavigation(bottomTabs, navHostFragment)   // both can be active
navigationView.findMenuItem(R.id.inbox)?.setBadge(Badge.NUMERIC(5))
```

- A top-level destination needs the **same ID** in the drawer menu, the bottom menu and the navigation graph.
- To expand or collapse, call `toolbarLayout.setExpanded()`, not `toolbarLayout.appBarLayout.setExpanded()`. The second is undone on rotation or fold.
- For a screen with unsaved changes, pass a `navigationGuard` to `setupNavigation()`.

## 13. Extras

- **Fade content behind the bars:** override `shouldExtendEdgeEffectTop()` and `shouldExtendEdgeEffectBottom()`. If rows sit on the gray corner color, return it from `getFadingEdgeColor()` to avoid a visible seam: `requireContext().getRoundedCornerColor()`.
- **App-bar suggestions:** `setAppBarSuggestion(listOf(SuggestAppBarData(…)), viewLifecycleOwner)` replaces a hand-built `SuggestAppBarModel`. `setAppBarSuggestView()` still works.
- **Pop-over destinations:** give an `<activity>` destination a boolean argument `activityIsPopOver` (`navArgPopOver`) that defaults to `true`.
- **Tips:** `showTipPopUp(…)` waits for the anchor and follows the lifecycle.
- **QR titles:** `QrScanResultContract` returns a suggested title along with the content. `QrScanContract` is unchanged.

---

## Checklist

- [ ] The [search command](#before-you-start) prints nothing that still needs changing
- [ ] JDK and `jvmTarget` are 24, and no `sesl8` or `sesl.androidx.core:core-ktx` dependency is left
- [ ] Each `theming-meta` `UID` starts with your own prefix, and palette colors apply on a One UI 9 device
- [ ] `./gradlew lint` reports no errors from the library's rules
- [ ] Every activity that hosts a `DataStorePreferenceFragment` or `AbsFloatingScrollFragment` is a `ToolbarLayoutHost`
- [ ] The last row of every list can scroll clear of the bottom bar, with gesture navigation and with buttons
- [ ] Rotating, folding and resizing keep the app bar, search and selection as they were
- [ ] Search and selection mode open, close with Back, and hand over to each other
- [ ] Tablet or unfolded: content width, top tabs, drawer and pop-overs look right
- [ ] You checked all this on a real Samsung device; emulators don't have Samsung's framework, so blur, theming and pop-overs behave differently
