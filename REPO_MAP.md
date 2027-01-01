# Lyra Music Repo Map (238 files)

## app\build.gradle.kts (4.9 KB)

## app\proguard-rules.pro (1.7 KB)

## app\src\androidTest\java\com\deep\musicplayer\ExampleInstrumentedTest.kt (0.7 KB)
  package com.deep.musicplayer
  class ExampleInstrumentedTest {
  fun useAppContext() {

## app\src\main\AndroidManifest.xml (3.7 KB)

## app\src\main\java\com\deep\musicplayer\AIMoodRepository.kt (3.9 KB)
  package com.deep.musicplayer
  data class MoodProfile(
  object AIMoodRepository {
  suspend fun generateMoodPlaylist(mood: MoodProfile): Album = coroutineScope {
  suspend fun generateCustomPromptPlaylist(prompt: String): Album = withContext(Dispatchers.IO) {

## app\src\main\java\com\deep\musicplayer\AlbumCache.kt (0.6 KB)
  package com.deep.musicplayer
  object AlbumCache {
  fun getTracks(albumId: String): List<Track>? {
  fun putTracks(albumId: String, tracks: List<Track>) {
  fun clear() {

## app\src\main\java\com\deep\musicplayer\AlbumDetailBottomSheet.kt (6.4 KB)
  package com.deep.musicplayer
  fun AlbumDetailBottomSheet(

## app\src\main\java\com\deep\musicplayer\AlbumDetailScreen.kt (7.8 KB)
  package com.deep.musicplayer
  fun AlbumDetailScreen(

## app\src\main\java\com\deep\musicplayer\AlbumQueue.kt (1 KB)
  package com.deep.musicplayer
  class AlbumQueue(
  override suspend fun getInitialStatus(): Queue.Status {
  override fun hasNextPage(): Boolean = true
  override suspend fun nextPage(): List<Track> = withContext(Dispatchers.IO) {

## app\src\main\java\com\deep\musicplayer\AndroidAuto.kt (21.9 KB)
  package com.deep.musicplayer
  object AndroidAutoLibrary {
  data class PlayRequest(val queue: List<Track>, val startIndex: Int, val title: String?)
  fun rootParams(): LibraryParams = LibraryParams.Builder()
  fun rootItem(): MediaItem = folder(ROOT, "Lyra")
  fun recentRootItem(): MediaItem = folder(RECENT_ROOT, "Recent")
  suspend fun children(parentId: String): List<MediaItem>? = when {
  fun item(mediaId: String): MediaItem? {
  fun searchResultItems(): List<MediaItem> =
  suspend fun search(query: String): List<Track> {
  fun isLibraryRequest(item: MediaItem): Boolean =
  suspend fun resolvePlay(item: MediaItem): PlayRequest? {
  private fun fromFolder(ctx: String): PlayRequest? {
  fun <T> paginate(items: List<T>, page: Int, pageSize: Int): List<T> {
  private fun rootChildren(): List<MediaItem> = listOf(
  private fun libraryChildren(): List<MediaItem> = listOf(
  private fun equalizerChildren(): List<MediaItem> = listOf(
  private suspend fun loadForYou(): List<Track> {
  private fun isTrackFolder(id: String): Boolean =
  private fun tracksFor(ctx: String): List<Track> = when {
  private fun titleFor(ctx: String): String? = when {
  private fun countLabel(count: Int) = if (count == 1) "1 song" else "$count songs"
  private fun playableId(ctx: String, trackId: String) =
  private fun parseTrackId(mediaId: String): Pair<String, String>? {
  private fun trackItem(ctx: String, track: Track): MediaItem {
  private fun folder(
  private fun browseArt(url: String): String {
  private object AutoIcons {
  enum class Kind(val path: String, val top: Int, val bottom: Int) {
  fun png(kind: Kind, tile: Boolean): ByteArray? {
  private fun render(kind: Kind, tile: Boolean): ByteArray {

## app\src\main\java\com\deep\musicplayer\AppleMusicSlider.kt (10.8 KB)
  package com.deep.musicplayer
  fun AppleMusicSlider(

## app\src\main\java\com\deep\musicplayer\AppUpdateDialog.kt (15.3 KB)
  package com.deep.musicplayer
  fun AppUpdateDialog(

## app\src\main\java\com\deep\musicplayer\AppUpdateManager.kt (10.2 KB)
  package com.deep.musicplayer
  data class AppUpdateInfo(
  object AppUpdateManager {
  suspend fun checkForUpdates(currentVersionCode: Int = 410): AppUpdateInfo = withContext(Dispatchers.IO) {
  fun showUpdateNotification(context: Context, info: AppUpdateInfo) {
  fun openDownloadUrl(context: Context, downloadUrl: String) {
  fun getDownloadedApkFile(context: Context, versionName: String): File {
  fun verifySha256(file: File, expectedSha256: String?): Boolean {
  fun isApkDownloaded(context: Context, versionName: String): Boolean {
  fun installDownloadedApk(context: Context, versionName: String, expectedSha256: String? = null): Boolean {
  suspend fun downloadUpdateApk(

## app\src\main\java\com\deep\musicplayer\ArtistCredits.kt (1 KB)
  package com.deep.musicplayer
  data class ArtistCredit(
  object ArtistCreditParser {
  fun parseCredits(artistByline: String): List<ArtistCredit> {

## app\src\main\java\com\deep\musicplayer\ArtistDetailScreen.kt (7.4 KB)
  package com.deep.musicplayer
  fun ArtistDetailScreen(

## app\src\main\java\com\deep\musicplayer\ArtistPageCache.kt (1.5 KB)
  package com.deep.musicplayer
  object ArtistPageCache {
  private fun normalizeKey(name: String): String =
  fun getPage(artistName: String): ParsedArtistPage? {
  fun putPage(artistName: String, page: ParsedArtistPage) {
  fun getCatalog(artistName: String): ArtistCatalog? {
  fun putCatalog(artistName: String, catalog: ArtistCatalog) {
  fun clear() {

## app\src\main\java\com\deep\musicplayer\ArtistRadioQueue.kt (1.1 KB)
  package com.deep.musicplayer
  class ArtistRadioQueue(
  override suspend fun getInitialStatus(): Queue.Status = withContext(Dispatchers.IO) {
  override fun hasNextPage(): Boolean = true
  override suspend fun nextPage(): List<Track> = withContext(Dispatchers.IO) {

## app\src\main\java\com\deep\musicplayer\ArtworkRepository.kt (22.1 KB)
  package com.deep.musicplayer
  data class Art(val url: String, val seedArgb: Int? = null, val source: String)
  interface ArtSource {
  suspend fun album(artist: String, album: String): Art?
  suspend fun artist(name: String, knownTrack: String? = null): Art?
  suspend fun track(artist: String, title: String): Art? = album(artist, title)
  fun cleanYouTubeArt(url: String?, px: Int = 1200): String? {
  internal class Http(private val client: OkHttpClient) {
  suspend fun getJson(url: HttpUrl, headers: Map<String, String> = emptyMap()): JSONObject? =
  internal fun norm(s: String): String {
  internal fun artistCandidates(raw: String): List<String> {
  internal fun sameName(a: String, b: String): Boolean {
  private inline fun JSONArray.firstOrNull(predicate: (JSONObject) -> Boolean): JSONObject? {
  class AppleMusicSource internal constructor(
  private suspend fun search(term: String, type: String): JSONArray? {
  private fun toArt(attrs: JSONObject): Art? {
  override suspend fun album(artist: String, album: String): Art? =
  override suspend fun artist(name: String, knownTrack: String?): Art? =
  class ITunesSource internal constructor(private val http: Http) : ArtSource {
  override suspend fun album(artist: String, album: String): Art? {
  override suspend fun track(artist: String, title: String): Art? {
  override suspend fun artist(name: String, knownTrack: String?): Art? = null     // iTunes has no artist photos
  class DeezerSource internal constructor(private val http: Http) : ArtSource {
  private fun String.isPlaceholder() = isBlank() || contains("//-") || Regex("/(artist|cover)//").containsMatchIn(this)
  override suspend fun album(artist: String, album: String): Art? {
  override suspend fun track(artist: String, title: String): Art? {
  override suspend fun artist(name: String, knownTrack: String?): Art? {
  interface ArtCache {
  fun get(key: String): Art?
  fun put(key: String, art: Art)
  class MemoryAndPrefsCache(context: Context) : ArtCache {
  override fun get(key: String): Art? = mem.get(key) ?: prefs.getString(key, null)?.let { raw ->
  override fun put(key: String, art: Art) {
  class ArtworkRepository(
  private fun albumKey(artist: String, album: String) =
  ... (+14 more)

## app\src\main\java\com\deep\musicplayer\automix\AdvancedAutomixPlanner.kt (11.3 KB)
  package com.deep.musicplayer.automix
  enum class TransitionTier {
  data class TransitionPolicyVerdict(
  fun assessTransition(
  fun planTransition(
  class AdvancedAutomixPlanner(private val userMinFadeSec: Double = SettingsManager.crossfadeDurationSec.toDouble()) {
  private fun floorStep(x: Int) = steps.lastOrNull { it <= x } ?: 0
  private fun ceilStep(x: Double) = steps.firstOrNull { it >= x } ?: steps.last()
  fun plan(a: TrackAnalysis, aSpeed: Double, b: TrackAnalysis, notBeforeSec: Double): TransitionPlan {
  private fun findTrigger(a: TrackAnalysis, fadeSec: Double, notBefore: Double): Double? {
  private fun isKeyCompatible(key1: String, key2: String): Boolean {

## app\src\main\java\com\deep\musicplayer\automix\AutomixCompatibilityAnalyzer.kt (6.4 KB)
  package com.deep.musicplayer.automix
  data class AutomixMatchScore(
  object AutomixCompatibilityAnalyzer {
  class BpmMatch(val target: Double, val score: Double, val rate: Double)
  fun penalty(d: Double): Double {
  fun bpmMatch(bpmA: Double, bpmB: Double): BpmMatch {
  fun calculateBpmScore(bpmA: Double, bpmB: Double, reasons: MutableList<String>? = null): Double {
  private fun parse(k: String?) = k?.trim()?.let { camelot.matchEntire(it) }
  fun calculateKeyScore(a: String?, b: String?, reasons: MutableList<String>? = null): Double {
  fun calculateVocalScore(v1: Double, v2: Double, reasons: MutableList<String>? = null): Double {
  fun scoreTransition(current: TrackAnalysis, candidate: TrackAnalysis): AutomixMatchScore {
  fun toCamelotCode(key: String?): String? {

## app\src\main\java\com\deep\musicplayer\automix\AutomixEngine.kt (12.9 KB)
  package com.deep.musicplayer.automix
  object AnalysisCache {
  fun init(context: Context) {
  fun get(id: String): TrackAnalysis? {
  fun put(id: String, analysis: TrackAnalysis) {
  data class AutomixSchedule(
  object AutomixEngine {
  fun analyzeTrack(track: Track?): TrackAnalysis {
  fun getOrEstimateAnalysis(track: Track?): TrackAnalysis {
  private fun parseBpmAndKeyFromText(text: String): Pair<Double?, String?> {
  fun buildSchedule(
  fun evaluateAndLog(

## app\src\main\java\com\deep\musicplayer\automix\AutomixModels.kt (2.8 KB)
  package com.deep.musicplayer.automix
  enum class TransitionStyle {
  enum class FilterTransitionVariant {
  companion object {
  enum class CrossfadeMode {
  data class EnergySample(
  data class MixCandidate(
  data class TransitionTrackInfo(
  data class TrackAnalysis(
  companion object {
  fun TrackAnalysis.trusted(): Boolean =
  data class TransitionPlan(
  fun echoTailSeconds(echoSeconds: Double): Double {
  enum class FadeCurve {
  fun easeInOut(t: Double): Double {

## app\src\main\java\com\deep\musicplayer\automix\AutomixQueuePlanner.kt (3.2 KB)
  package com.deep.musicplayer.automix
  object AutomixQueuePlanner {
  data class SelectedCandidate(
  fun selectBestNextTrack(
  fun sortUpcomingQueueForAutomix(

## app\src\main\java\com\deep\musicplayer\automix\AutoMixVisualFeed.kt (4.9 KB)
  package com.deep.musicplayer.automix
  enum class AutoMixVisualPhase {
  data class AutoMixVisualTrack(
  data class AutoMixArtworkWindow(
  object AutoMixArtworkTuning {
  fun windowAfter(swap: Double, end: Double, elapsed: Double): AutoMixArtworkWindow? {
  data class AutoMixVisualState(
  object AutoMixVisualFeed {
  fun arm(outgoing: AutoMixVisualTrack, incoming: AutoMixVisualTrack): Long {
  fun pending(id: Long?): AutoMixVisualState? = mutableState.value?.takeIf {
  fun start(id: Long?, audioSeconds: Double) {
  fun swap(id: Long?, audioSeconds: Double, endSeconds: Double) {
  private fun windowAfter(swap: Double, end: Double): AutoMixArtworkWindow? =
  fun advance(id: Long?, audioSeconds: Double, endSeconds: Double) {
  fun complete(id: Long?) {
  fun cancel(id: Long? = mutableState.value?.generation) {

## app\src\main\java\com\deep\musicplayer\automix\BestPartAutomixManager.kt (4.4 KB)
  package com.deep.musicplayer.automix
  object BestPartAutomixManager {
  fun startBestPartAutomix(tracks: List<Track>, startIndex: Int = 0, onPlay: (List<Track>, Int) -> Unit) {
  fun stopBestPartAutomix() {
  suspend fun getBestPartCueAndDuration(track: Track): Pair<Long, Long> = withContext(Dispatchers.IO) {
  private fun calculateSnippetDuration(track: Track, bestStart: BestPartStart): Long {

## app\src\main\java\com\deep\musicplayer\automix\CrossfadeController.kt (31.8 KB)
  package com.deep.musicplayer.automix
  class CrossfadeController(
  private companion object {
  private fun cancelFadeTicker() {
  private fun smoothStep(edge0: Double, edge1: Double, x: Double): Double {
  private fun startFade(
  private fun bridgeListener(deck: Player) = object : Player.Listener {
  fun notifyDeckSwapped() {
  fun activatePreparedTrack(track: Track): Boolean {
  fun cancelTransition() {
  fun prepareIncoming(
  fun startTransition(
  private fun finishTransition(
  private fun handoffTransition(
  private fun positionInfo(player: Player): Player.PositionInfo {
  private fun cancelTransitionNow() {
  private fun smoothRetuneTo(
  private fun runOnMain(action: () -> Unit) {

## app\src\main\java\com\deep\musicplayer\automix\DjLyricLinkPlanner.kt (19.6 KB)
  package com.deep.musicplayer.automix
  object DjLyricLinkPlanner {
  data class DjLyricWord(
  data class DjLyricLink(
  data class DjLyricSchedule(
  fun fromSyllable(lines: List<SyllableLyricLine>): List<DjLyricWord> =
  fun fromLrc(lines: List<LrcLine>, trackDurationMs: Long): List<DjLyricWord> {
  internal fun normalize(raw: String): String =
  private fun isUsable(w: String): Boolean =
  private fun isDjPivot(normalized: String): Boolean =
  private fun phoneticSimilarity(a: String, b: String): Double {
  private fun bestPhoneticMatch(a: String, words: List<String>): Double =
  private fun energyAt(analysis: TrackAnalysis, timeMs: Long): Double {
  private fun energyMatch(energyA: Double, energyB: Double): Double =
  fun findLinks(
  private fun buildLink(
  fun toSchedule(link: DjLyricLink, outAnalysis: TrackAnalysis): DjLyricSchedule {

## app\src\main\java\com\deep\musicplayer\automix\LyricMixBuilder.kt (10.4 KB)
  package com.deep.musicplayer.automix
  typealias DjLyricSchedule = DjLyricLinkPlanner.DjLyricSchedule
  data class DjLyricMixResult(
  object DjLyricLinkStore {
  fun set(result: DjLyricMixResult) {
  fun clear() {
  fun owns(aId: String, bId: String): Boolean = aId in mixIds && bId in mixIds
  object LyricLinkStore {
  fun set(result: DjLyricMixResult) = DjLyricLinkStore.set(result)
  fun clear() = DjLyricLinkStore.clear()
  fun owns(aId: String, bId: String): Boolean = DjLyricLinkStore.owns(aId, bId)
  object LyricMixBuilder {
  private fun lyricContext(words: List<DjLyricLinkPlanner.DjLyricWord>, word: String, startMs: Long): String {
  suspend fun loadWords(track: Track): List<DjLyricLinkPlanner.DjLyricWord> {
  suspend fun build(

## app\src\main\java\com\deep\musicplayer\automix\TrackAnalysisAudioProcessor.kt (19.4 KB)
  package com.deep.musicplayer.automix
  class TrackAnalysisAudioProcessor(
  private data class AnalysisChunk(
  private companion object {
  fun setTrack(id: String, durationMs: Long, startPositionMs: Long = 0L) {
  override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
  override fun queueInput(inputBuffer: ByteBuffer) {
  internal class PcmTrackAnalyzer(
  private companion object {
  fun reset(id: String, startPositionMs: Long = 0L) {
  fun accept(
  fun accept(
  private fun accumulateChroma(effectiveSampleRate: Int) {
  private fun analyze(durationMs: Long, elapsedSeconds: Double): TrackAnalysis {
  private fun estimateTempo(): TempoEstimate {
  private fun estimateKey(): Pair<String, Double> {
  private fun fft(real: DoubleArray, imaginary: DoubleArray) {
  private data class TempoEstimate(

## app\src\main\java\com\deep\musicplayer\BatteryOptimizationHelper.kt (2.2 KB)
  package com.deep.musicplayer
  object BatteryOptimizationHelper {
  fun maybePrompt(activity: Activity) {
  fun openSettings(activity: Activity) {

## app\src\main\java\com\deep\musicplayer\BestPartCalculator.kt (10.1 KB)
  package com.deep.musicplayer
  data class Heatmap(val segmentMs: Long, val intensity: List<Float>) {
  data class BestPartStart(val startMs: Long, val source: Source) {
  enum class Source {
  object BestPartCalculator {
  fun parseHeatmap(root: JSONObject): Heatmap? {
  private fun findObjectsWithKey(root: Any, key: String): List<JSONObject> {
  fun peakMs(heat: Heatmap, durationMs: Long = 0): Long? {
  fun chorusMs(lines: List<LrcLine>, durationMs: Long): Long? {
  fun snap(targetMs: Long, lines: List<LrcLine>): Long {
  fun fallbackMs(durationMs: Long): Long = when {
  fun pick(heat: Heatmap?, lines: List<LrcLine>, durationMs: Long): BestPartStart {
  fun calculateBestPartStart(
  fun calculateBestPartMs(
  suspend fun resolveAndCalculate(
  private fun normalize(text: String) = text.lowercase().filter { it.isLetterOrDigit() }

## app\src\main\java\com\deep\musicplayer\canvas\OpenTuneCanvas.kt (5.3 KB)
  package com.deep.musicplayer.canvas
  data class CanvasArtwork(
  object OpenTuneCanvas {
  private data class CacheEntry(
  suspend fun getBySongArtist(
  suspend fun getByAlbumId(albumId: String): CanvasArtwork? = withContext(Dispatchers.IO) {
  suspend fun getByAlbumUrl(urlStr: String): CanvasArtwork? = withContext(Dispatchers.IO) {
  suspend fun isHealthy(): Boolean = withContext(Dispatchers.IO) {
  private fun fetchArtwork(url: HttpUrl): CanvasArtwork? {
  private fun cacheKey(prefix: String, vararg parts: String): String {

## app\src\main\java\com\deep\musicplayer\ContentSanitizer.kt (2 KB)
  package com.deep.musicplayer
  object ContentSanitizer {
  fun isSafeTrack(track: Track): Boolean {
  fun isSafeAlbum(album: Album): Boolean {
  fun filterSafeTracks(tracks: List<Track>): List<Track> {
  fun filterSafeAlbums(albums: List<Album>): List<Album> {

## app\src\main\java\com\deep\musicplayer\data\innertube\HomeCache.kt (19.4 KB)
  package com.deep.musicplayer.data.innertube
  object HomeCache {
  private fun currentYear(): Int = runCatching { Year.now().value }.getOrDefault(2026)
  fun isStale(): Boolean = System.currentTimeMillis() - loadedAtMs > MAX_AGE_MS
  fun init(context: Context) {
  suspend fun load(force: Boolean = false, isColdStart: Boolean = false) {
  suspend fun refresh() {
  private suspend fun loadSpeedDial() {
  suspend fun loadGenresOnDemand(force: Boolean = false) {
  suspend fun loadArtistsOnDemand(force: Boolean = false) {
  private suspend fun streamInto(slot: Int, browseId: String) {
  private suspend fun fetchTrendingPlaylistsSlot(slot: Int, title: String, query: String) {
  suspend fun fetchTrendingPlaylistsForCategory(categoryTitle: String, query: String): List<PlaylistTile> {
  private suspend fun fetchGenreSlot(slot: Int, chip: GenreChip) {
  private fun publishSlot(slot: Int, shelves: List<InnerTubeShelf>) {
  private suspend fun safe(block: suspend () -> Unit) {
  private fun trackToJson(t: Track) = JSONObject()
  private fun trackFromJson(o: JSONObject) = Track(
  private fun shelfToJson(s: InnerTubeShelf) = JSONObject()
  private fun shelfFromJson(o: JSONObject) = InnerTubeShelf(
  private fun <T> JSONArray?.mapObjects(f: (JSONObject) -> T): List<T> {
  private fun saveToDisk() {
  private fun restoreFromDisk() {

## app\src\main\java\com\deep\musicplayer\data\innertube\InnerTubeCookieManager.kt (2.9 KB)
  package com.deep.musicplayer.data.innertube
  object InnerTubeCookieManager {
  fun init(context: Context) {
  fun saveSession(context: Context, cookies: String, name: String? = null) {
  fun logout(context: Context) {
  fun hasApiSid(cookies: String): Boolean {

## app\src\main\java\com\deep\musicplayer\data\innertube\InnerTubeEngine.kt (107.9 KB)
  package com.deep.musicplayer.data.innertube
  data class InnerTubeShelf(
  data class PlaylistTile(
  data class GenreChip(
  object InnerTubeEngine {
  fun getSapisidHash(cookies: String, origin: String = "https://music.youtube.com"): String? {
  private fun buildClientContext(): JSONObject {
  fun buildClientContextFor(clientName: String): JSONObject {
  suspend fun resolveStreamUrl(videoId: String, clientName: String = "IOS"): ResolvedStream? = withContext(Dispatchers.IO)...
  private fun buildCleanVideoContext(clientName: String): JSONObject {
  private suspend fun postCleanYouTubeJson(url: String, body: JSONObject, ua: String): JSONObject? =
  suspend fun resolveVideoStreamUrl(
  suspend fun resolveVideoStreamCandidates(
  private fun probeVideoUrlPastCutoff(url: String, ua: String, isHls: Boolean): Boolean {
  private fun probeVideoUrl(url: String, ua: String, isHls: Boolean): Boolean {
  private fun parseExpiry(url: String): Long {
  data class PlaybackTracking(
  fun newCpn(): String {
  suspend fun playbackTracking(videoId: String): PlaybackTracking? = withContext(Dispatchers.IO) {
  suspend fun pingPlayback(url: String, cpn: String): Int = withContext(Dispatchers.IO) {
  suspend fun pingAtr(url: String, cpn: String): Int = withContext(Dispatchers.IO) {
  suspend fun pingWatchtime(url: String, cpn: String, positionSec: Long, final: Boolean): Int = withContext(Dispatchers.IO...
  private suspend fun Call.await(): Response = suspendCancellableCoroutine { cont ->
  private suspend fun postJson(endpoint: String, body: JSONObject): JSONObject? = withContext(Dispatchers.IO) {
  private suspend fun postJsonUrl(url: String, body: JSONObject): JSONObject? = withContext(Dispatchers.IO) {
  private suspend fun browseRaw(browseId: String, params: String? = null): JSONObject? =
  private suspend fun browseContinuation(continuation: String): JSONObject? =
  private suspend fun searchRaw(query: String, params: String): JSONObject? =
  private suspend fun searchYouTubeRaw(query: String, params: String?): JSONObject? {
  private suspend fun searchContinuationRaw(continuation: String): JSONObject? =
  private fun findContinuationToken(node: Any?): String? {
  suspend fun streamShelves(
  private suspend fun fetchAllShelves(firstRoot: JSONObject?, maxPages: Int = 3): List<InnerTubeShelf> {
  suspend fun fetchAccountName(): String? = withContext(Dispatchers.IO) {
  suspend fun getRadioTracks(videoId: String): List<Track> = withContext(Dispatchers.IO) {
  ... (+56 more)

## app\src\main\java\com\deep\musicplayer\data\innertube\ModelAdapters.kt (1.5 KB)
  package com.deep.musicplayer.data.innertube
  data class Song(
  data class Shelf(
  data class ArtistResult(
  data class ParsedArtistPage(
  fun Song.toTrack(): Track = Track(
  fun Shelf.toAlbum(): Album = Album(
  fun ArtistResult.toArtist(): Artist = Artist(

## app\src\main\java\com\deep\musicplayer\data\innertube\PersonalHome.kt (28.5 KB)
  package com.deep.musicplayer.data.innertube
  data class PersonalSection(
  enum class Kind { TRACKS, CHART, TILES, ARTISTS }
  fun InnerTubeShelf.toPersonalSection(prefix: String, subtitle: String = ""): PersonalSection? {
  object PersonalHome {
  fun init(context: Context) {
  fun isStale(): Boolean = System.currentTimeMillis() - loadedAtMs > MAX_AGE_MS
  fun dismissItem(id: String) {
  suspend fun load(force: Boolean = false, context: Context? = null) {
  suspend fun selectMood(chip: GenreChip?) {
  private suspend fun loadMoodChips() {
  private suspend fun loadOfficialFeed(slot: Int) {
  private suspend fun loadNewReleases() {
  private suspend fun loadTasteAndPersonalizedContent(recentSearches: List<String>) = coroutineScope {
  private fun pickTimeOfDayPlaylistQuery(topArtists: List<String>, year: Int): Pair<String, String> {
  private fun rankForFreshness(tiles: List<PlaylistTile>): List<PlaylistTile> {
  private fun <T> rotateList(list: List<T>, offset: Int): List<T> {
  private fun currentYear(): Int = runCatching { Year.now().value }.getOrDefault(2026)
  private fun isRealArtist(name: String): Boolean {
  private fun primaryArtist(raw: String): String =
  private fun publish(slot: Int, list: List<PersonalSection>) {
  private fun flatten(): List<PersonalSection> {
  private suspend fun safe(block: suspend () -> Unit) {
  private fun trackJson(t: Track) = JSONObject()
  private fun tileJson(t: PlaylistTile) = JSONObject()
  private fun sectionJson(s: PersonalSection) = JSONObject()
  private fun <T> JSONArray?.mapObjects(f: (JSONObject) -> T): List<T> =
  private fun sectionFromJson(o: JSONObject) = PersonalSection(
  private fun saveToDisk() {
  private fun restoreFromDisk() {

## app\src\main\java\com\deep\musicplayer\data\innertube\PlaybackTracker.kt (5.8 KB)
  package com.deep.musicplayer.data.innertube
  object PlaybackTracker {
  private class Session(
  fun onPlaying(videoId: String) {
  fun onTrackChanged(positionSeconds: Long) {
  fun onProgress(videoId: String, positionSeconds: Long) {
  fun onPlaybackFinished(positionSeconds: Long) {
  private suspend fun openWithRetries(videoId: String) {
  private suspend fun open(videoId: String): Boolean = lock.withLock {
  private suspend fun flush(target: Session, positionSeconds: Long, final: Boolean = false) {

## app\src\main\java\com\deep\musicplayer\data\innertube\TrackHeatmapResolver.kt (5.6 KB)
  package com.deep.musicplayer.data.innertube
  data class HeatMarker(
  data class BestPartSegment(
  object TrackHeatmapResolver {
  suspend fun resolveBestPart(
  private fun collectHeatMarkers(node: Any?, out: MutableList<HeatMarker>) {
  private fun pickBestWindow(

## app\src\main\java\com\deep\musicplayer\data\innertube\YouTubeAccountSync.kt (3.2 KB)
  package com.deep.musicplayer.data.innertube
  object YouTubeAccountSync {
  suspend fun syncAccountData(context: Context): Int = withContext(Dispatchers.IO) {

## app\src\main\java\com\deep\musicplayer\data\recap\RecapDatabaseHelper.kt (8.3 KB)
  package com.deep.musicplayer.data.recap
  data class ListeningEvent(
  data class TopTrackStat(
  data class TopArtistStat(
  class RecapDatabaseHelper(context: Context) : SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {
  companion object {
  override fun onCreate(db: SQLiteDatabase) {
  override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
  private fun createIndexes(db: SQLiteDatabase) {
  fun insertEvent(event: ListeningEvent) {
  fun getTotalListeningTimeMs(startTime: Long, endTime: Long): Long {
  fun getSongsListenedMoreThanTwice(startTime: Long, endTime: Long): List<TopTrackStat> {
  fun getTopArtists(startTime: Long, endTime: Long, limit: Int = 5): List<TopArtistStat> {
  fun getExponentialDecaySpeedDialTracks(limit: Int = 26): List<Track> {

## app\src\main\java\com\deep\musicplayer\data\recap\RecapRepository.kt (4.1 KB)
  package com.deep.musicplayer.data.recap
  data class RecapSummary(
  object RecapRepository {
  fun init(context: Context) {
  suspend fun getExponentialDecaySpeedDialTracks(limit: Int = 26): List<Track> = withContext(Dispatchers.IO) {
  suspend fun logTrackListening(
  suspend fun getWeeklyRecap(): RecapSummary = withContext(Dispatchers.IO) {
  suspend fun getMonthlyRecap(): RecapSummary = withContext(Dispatchers.IO) {
  private fun emptySummary(title: String) = RecapSummary(

## app\src\main\java\com\deep\musicplayer\data\spotify\SpotifyAuthManager.kt (42.3 KB)
  package com.deep.musicplayer.data.spotify
  object SpotifySync {
  fun start(context: Context, onComplete: ((Int) -> Unit)? = null) {
  object SpotifyAuthManager {
  fun init(context: Context) {
  fun hasSpDc(cookies: String?): Boolean = !cookies.isNullOrBlank() && cookies.contains("sp_dc=")
  fun extractSpDc(cookies: String?): String? {
  fun saveSession(
  fun logout(context: Context) {
  internal suspend fun refreshHomeHash(): Boolean = withContext(Dispatchers.IO) {
  internal suspend fun refreshCanvasHash(spotifyTrackId: String? = null): Boolean = withContext(Dispatchers.IO) {
  internal suspend fun getClientToken(): String? = withContext(Dispatchers.IO) {
  suspend fun fetchUserProfile(token: String): Pair<String?, String?>? = withContext(Dispatchers.IO) {
  suspend fun getValidAccessToken(): String? = withContext(Dispatchers.IO) {
  private fun mintTokenOverHttp(dc: String): Triple<String, Long, String?>? {
  private suspend fun harvest(
  internal suspend fun queryPathfinder(
  internal fun parsePathfinderTrack(data: JSONObject): Track? {
  suspend fun syncSpotifyUserLibrary(context: Context): Int = withContext(Dispatchers.IO) {
  suspend fun fetchLikedSongs(): List<Track> = withContext(Dispatchers.IO) {
  suspend fun refreshUserPlaylists(): List<Album>? = withContext(Dispatchers.IO) {
  private suspend fun fetchAllLikedTracksPathfinder(token: String, retried: Boolean = false): List<Track> {
  private suspend fun fetchAllPlaylistsPathfinder(token: String): List<Album> {

## app\src\main\java\com\deep\musicplayer\data\spotify\SpotifyCanvasProvider.kt (11.9 KB)
  package com.deep.musicplayer.data.spotify
  data class SpotifyCanvasLookup(
  object SpotifyCanvasProvider {
  suspend fun getCanvasWithDiagnostics(
  private suspend fun fetchViaPathfinder(
  private suspend fun fetchViaSpClientProtobuf(trackUri: String, token: String): Pair<String?, String> {
  private suspend fun resolveSpotifyCandidateIds(
  private fun encodeEntityCanvazRequest(trackUri: String): ByteArray {
  private fun ByteArrayOutputStream.writeVarint(value: Int) {
  private fun extractCanvasUrlFromJson(node: Any?): String? {
  fun clearCache() {

## app\src\main\java\com\deep\musicplayer\data\spotify\SpotifyCanvasVault.kt (25.2 KB)
  package com.deep.musicplayer.data.spotify
  private data class CanvasBatchTarget(
  object SpotifyCanvasVault {
  fun init(context: Context) {
  fun lookupCached(trackId: String, title: String, artist: String): String? {
  suspend fun prefetchTracks(context: Context, tracks: List<Track>) = withContext(Dispatchers.IO) {
  suspend fun syncAllLibraryCanvases(
  suspend fun fetchForTrack(
  suspend fun verifyTokenForCanvas(): String = withContext(Dispatchers.IO) {
  fun clearVault() {
  private fun resolveSpotifyIdViaSonglink(trackId: String): Pair<String?, Int> {
  private suspend fun runBatchFetch(
  private fun recordCanvas(
  private fun fetchBatchFromSpClient(
  private fun encodeBatchEntityCanvazRequest(trackUris: List<String>): ByteArray {
  private fun decodeBatchEntityCanvazResponse(bytes: ByteArray): Map<String, String> {
  private fun parseSingleCanvaz(bytes: ByteArray, start: Int, end: Int): Pair<String, String>? {
  private fun readVarint(bytes: ByteArray, start: Int, end: Int): Pair<Long, Int>? {
  private fun skipField(bytes: ByteArray, pos: Int, end: Int, wireType: Int): Int? = when (wireType) {
  private fun ByteArrayOutputStream.writeVarint(value: Int) {
  private fun extractSpotifyId(raw: String): String? {
  private fun extractYouTubeId(raw: String): String? {
  private fun metaKey(title: String, artist: String): String {
  private fun saveToDisk() {
  private fun loadFromDisk() {

## app\src\main\java\com\deep\musicplayer\data\spotify\SpotifyTrackMatcher.kt (5.2 KB)
  package com.deep.musicplayer.data.spotify
  object SpotifyTrackMatcher {
  suspend fun resolvePlayableTrack(track: Track): Track? = withContext(Dispatchers.IO) {
  private fun scoreCandidate(target: Track, candidate: Track): Int {
  private fun normalizeTitle(raw: String): String {
  fun getResolvedTrack(spotifyId: String): Track? = resolvedCache[spotifyId]
  fun getSpotifyIdForYouTubeId(ytTrackId: String): String? = ytToSpotifyId[ytTrackId]
  fun invalidate(spotifyId: String) {
  fun clearCache() {

## app\src\main\java\com\deep\musicplayer\data\stats\BackupManager.kt (3.3 KB)
  package com.deep.musicplayer.data.stats
  data class LyraBackupData(
  object BackupManager {
  fun suggestedBackupName(): String {
  suspend fun exportToUri(context: Context, targetUri: Uri): Boolean = withContext(Dispatchers.IO) {
  suspend fun importFromUri(context: Context, sourceUri: Uri): Boolean = withContext(Dispatchers.IO) {

## app\src\main\java\com\deep\musicplayer\data\UiState.kt (1.8 KB)
  package com.deep.musicplayer.data
  sealed interface UiState<out T> {
  data object Loading : UiState<Nothing>
  data class Success<T>(val data: T) : UiState<T>
  data class Error(val message: String) : UiState<Nothing>
  fun <T> StateHost(
  fun ErrorCard(

## app\src\main\java\com\deep\musicplayer\DebugActivity.kt (13.5 KB)
  package com.deep.musicplayer
  class DebugActivity : ComponentActivity() {
  companion object {
  override fun onCreate(savedInstanceState: Bundle?) {
  private fun CrashReportScreen(
  private fun buildCrashReport(context: Context, timestampText: String, stack: String): String {
  private fun buildDeviceInfo(context: Context): List<Pair<String, String>> {

## app\src\main\java\com\deep\musicplayer\DownloadedSongsManager.kt (8.9 KB)
  package com.deep.musicplayer
  object DownloadedSongsManager {
  fun init(context: Context) {
  private fun loadDownloadedSongs() {
  private fun persist() {
  fun isDownloaded(track: Track): Boolean {
  fun addDownloadedTrack(track: Track) {
  fun getLocalTrackFile(context: Context, track: Track): File? {
  fun removeDownloadedTrack(context: Context, track: Track) {
  enum class DownloadStatus {
  fun downloadTrackToDevice(context: Context, track: Track) {

## app\src\main\java\com\deep\musicplayer\DynamicColorExtractor.kt (6.8 KB)
  package com.deep.musicplayer
  data class DominantColors(
  fun rememberDominantColors(

## app\src\main\java\com\deep\musicplayer\EmptyQueue.kt (0.4 KB)
  package com.deep.musicplayer
  object EmptyQueue : Queue {
  override suspend fun getInitialStatus(): Queue.Status {
  override fun hasNextPage(): Boolean = false
  override suspend fun nextPage(): List<Track> = emptyList()

## app\src\main\java\com\deep\musicplayer\EqBottomSheet.kt (63 KB)
  package com.deep.musicplayer
  private enum class EqControlMode(val label: String) {
  private enum class EqCategory(val label: String) {
  private fun categoryOf(p: AutoEqProfile): EqCategory = when {
  fun EqBottomSheet(
  fun EqualizerContent(
  private fun HoldToComparePill(
  private fun InteractiveCurveCard(
  private fun EnhancerSlider(
  private fun PresetGlassCard(
  private fun SaveCustomPresetDialog(
  private fun toneCurve(x: Float, y: Float, focused: Boolean): List<Int> {
  private fun TonePad(
  private fun VerticalBandSlider(
  private fun SuggestionCard(name: String, accent: Color, onApply: () -> Unit) {
  private fun StrengthSlider(label: String, value: Int, enabled: Boolean, onChange: (Int) -> Unit) {
  private fun CategoryTabs(selected: EqCategory, onSelect: (EqCategory) -> Unit) {
  private fun PresetCard(profile: AutoEqProfile, selected: Boolean, onClick: () -> Unit) {
  private fun MiniCurve(
  private fun eqSmoothPath(pts: List<Offset>): Path = Path().apply {

## app\src\main\java\com\deep\musicplayer\Eqextras.kt (3.7 KB)
  package com.deep.musicplayer
  object SpatialAudioHelper {
  fun isSystemSpatialActive(context: Context): Boolean {
  fun openSystemSoundSettings(context: Context) {

## app\src\main\java\com\deep\musicplayer\EqStudioDsp.kt (8.5 KB)
  package com.deep.musicplayer
  data class CustomEqPreset(
  enum class RoomReverbPreset(val label: String, val presetValue: Short) {
  object EqStudioDsp {
  fun init(context: Context) {
  fun attachToSession(audioSessionId: Int) {
  fun setPreamp(db: Int) {
  fun setReverbPreset(preset: RoomReverbPreset) {
  fun setCompareBypass(bypass: Boolean) {
  fun syncWithMasterEnable() {
  fun resetExtras() {
  fun normalizeHeadroom(maxSafePeakDb: Int = 6) {
  fun saveCustomPreset(rawName: String): Boolean {
  fun applyCustomPreset(preset: CustomEqPreset) {
  fun deleteCustomPreset(name: String) {
  private fun applyHardwareEffects() {
  private fun loadCustomPresets(preferences: SharedPreferences) {
  private fun persistCustomPresets() {
  fun releaseEffects() {

## app\src\main\java\com\deep\musicplayer\EqualizerManager.kt (18.9 KB)
  package com.deep.musicplayer
  data class AutoEqProfile(
  object EqualizerManager {
  fun recordPresetUsage(presetName: String) {
  fun init(context: Context) {
  private fun saveState() {
  fun reset() {
  fun attachToAudioSession(audioSessionId: Int) {
  private fun levelAtHz(hz: Float): Float {
  fun applyAllSettings() {
  fun toggleEnable(enable: Boolean) {
  fun setCompareBypass(bypass: Boolean) {
  fun toggleLoudnessNormalization(enable: Boolean) {
  fun calculateToneCurve(x: Float, y: Float, focused: Boolean): List<Int> {
  fun setTone(x: Float, y: Float, focused: Boolean) {
  fun setBand(bandIndex: Int, levelDb: Int) {
  fun setBands(levels: List<Int>) {
  fun setBass(strength: Int) {
  fun setVirtual(strength: Int) {
  fun applyPreset(presetName: String) {
  fun suggestPreset(recentTracks: List<Track>): String {
  fun release() {

## app\src\main\java\com\deep\musicplayer\ExpandablePlayer.kt (33.2 KB)
  package com.deep.musicplayer
  class PlayerSheetState {
  suspend fun expand() { progress.animateTo(1f, sheetSpec) }
  suspend fun collapse() { progress.animateTo(0f, sheetSpec) }
  fun rememberPlayerSheetState() = remember { PlayerSheetState() }
  fun ExpandablePlayer(
  private fun PlayerStatusBarController(hideStatusBar: Boolean) {
  fun applyBarVisibility(hide: Boolean) {

## app\src\main\java\com\deep\musicplayer\ExploreTabScreen.kt (47.6 KB)
  package com.deep.musicplayer
  data class MoodCategory(
  fun ExploreTabScreen(
  private fun ExploreGridPage(
  private fun GenrePlaylistsPage(
  private fun GlassExplorePlaylistCard(
  private fun GlassMoodCard(
  private fun parseHexColor(hex: String?): Color? {

## app\src\main\java\com\deep\musicplayer\FollowedArtistsManager.kt (2.5 KB)
  package com.deep.musicplayer
  object FollowedArtistsManager {
  fun init(context: Context) {
  private fun loadFollowedArtists() {
  private fun persist() {
  fun isFollowed(artistName: String): Boolean {
  fun toggleFollow(artist: Artist) {

## app\src\main\java\com\deep\musicplayer\GeminiLLMManager.kt (13.4 KB)
  package com.deep.musicplayer
  enum class LyricsMode { ORIGINAL, TRANSLATE, ROMANIZE }
  data class GeminiTrackInfo(
  data class GeminiPlaylistResult(
  data class GeminiLyricTransitionCandidate(
  object GeminiLLMManager {
  fun init(context: Context) {
  fun saveApiKey(context: Context, key: String) {
  suspend fun rankLyricTransitions(
  suspend fun rewriteLyrics(lines: List<String>, mode: LyricsMode): List<String>? =
  suspend fun generatePlaylistWithLLM(prompt: String): Album = coroutineScope {
  private suspend fun findExactTrackMatch(title: String, artist: String): Track? {

## app\src\main\java\com\deep\musicplayer\HomeScreenCache.kt (8.1 KB)
  package com.deep.musicplayer
  object HomeScreenCache {
  suspend fun refresh(forceNew: Boolean = false) = coroutineScope {

## app\src\main\java\com\deep\musicplayer\iTunesRepository.kt (12.2 KB)
  package com.deep.musicplayer
  object iTunesRepository {
  suspend fun getUSTopTracks(searchTerm: String): List<Track> = withContext(Dispatchers.IO) {
  suspend fun getArtistAlbums(artistName: String): List<Album> = withContext(Dispatchers.IO) {
  suspend fun verifyAndEnhanceTrack(track: Track): Track = withContext(Dispatchers.IO) {
  suspend fun getAppleMusicGlobalTop100(): List<Track> = withContext(Dispatchers.IO) {
  suspend fun getTop10SuperstarsTracks(): List<Track> = withContext(Dispatchers.IO) {
  suspend fun getTrendingTodayFamousPlaylist(): List<Track> = withContext(Dispatchers.IO) {
  suspend fun getTopStreamedTracksByGenreAndEra(genre: String, eraQuery: String = "2010 2026"): List<Track> = withContext(...

## app\src\main\java\com\deep\musicplayer\LibraryTabScreen.kt (48 KB)
  package com.deep.musicplayer
  fun LibraryTabScreen(
  private fun GlassStatCard(
  private fun GlassCategoryRow(
  private fun GlassSquareActionCard(
  private fun GlassPlaylistSquareCard(
  private fun GlassAlbumListRow(
  private fun GlassTracksCard(

## app\src\main\java\com\deep\musicplayer\LikedAlbumsManager.kt (2.3 KB)
  package com.deep.musicplayer
  object LikedAlbumsManager {
  fun init(context: Context) {
  private fun loadLikedAlbums() {
  private fun persist() {
  fun isLiked(album: Album): Boolean {
  fun toggleLike(album: Album) {

## app\src\main\java\com\deep\musicplayer\LikedSongsManager.kt (2.7 KB)
  package com.deep.musicplayer
  object LikedSongsManager {
  fun init(context: Context) {
  private fun loadLikedSongs() {
  private fun persist() {
  fun isLiked(track: Track): Boolean {
  fun toggleLike(track: Track) {
  fun syncFromYouTube(tracks: List<Track>) {

## app\src\main\java\com\deep\musicplayer\ListQueue.kt (0.8 KB)
  package com.deep.musicplayer
  class ListQueue(
  override suspend fun getInitialStatus(): Queue.Status {
  override fun hasNextPage(): Boolean = false
  override suspend fun nextPage(): List<Track> {

## app\src\main\java\com\deep\musicplayer\LocalMusicScanner.kt (3.5 KB)
  package com.deep.musicplayer
  object LocalMusicScanner {
  fun audioPermission(): String {
  fun hasAudioPermission(context: Context): Boolean {
  suspend fun loadSongs(context: Context): List<Track> = withContext(Dispatchers.IO) {

## app\src\main\java\com\deep\musicplayer\LyraShimmer.kt (7.6 KB)
  package com.deep.musicplayer
  fun Modifier.shimmerEffect(
  fun LyraWaveformLoading(
  fun HomeSkeletonScreen() {
  fun LyricsSkeletonScreen(

## app\src\main\java\com\deep\musicplayer\lyrics\EnhancedLrcParser.kt (3.3 KB)
  package com.deep.musicplayer.lyrics
  data class WordTimestamp(
  data class SyllableLyricLine(
  object EnhancedLrcParser {
  fun parse(lrcContent: String): List<SyllableLyricLine> {
  private fun parseTime(min: String, sec: String, millis: String?): Long {

## app\src\main\java\com\deep\musicplayer\lyrics\MultiLyricsProvider.kt (7.2 KB)
  package com.deep.musicplayer.lyrics
  object MultiLyricsProvider {
  suspend fun fetchBestLyrics(
  private fun fetchFromLrcLib(title: String, artist: String, durationSec: Long): String? {
  private fun fetchFromNetEase(title: String, artist: String): String? {
  private fun fetchFromKuGou(title: String, artist: String): String? {
  private fun fetchFromTextyl(title: String, artist: String): String? {
  private fun sanitizeTitle(raw: String): String {
  private fun sanitizeArtist(raw: String): String {

## app\src\main\java\com\deep\musicplayer\LyricsRepository.kt (15 KB)
  package com.deep.musicplayer
  data class LrcLine(
  object LyricsRepository {
  fun init(context: Context) {
  fun getMemoryCachedLyrics(title: String, artist: String): List<LrcLine>? {
  private fun cacheKey(title: String, artist: String): String {
  private fun readDisk(key: String): List<LrcLine>? = try {
  private fun writeDisk(key: String, lines: List<LrcLine>) {
  suspend fun getPlainLyrics(title: String, artist: String, durationSec: Int = 0): String? =
  suspend fun getRewritten(
  suspend fun getSyncedLyrics(title: String, artist: String, durationSec: Int = 0): List<LrcLine> = withContext(Dispatcher...
  private fun fetchFromLrcLibExact(title: String, artist: String, durationSec: Int): List<LrcLine> {
  suspend fun getRawLrcContent(title: String, artist: String, durationSec: Int = 0): String? = withContext(Dispatchers.IO)...
  private fun fetchFromLrcLibSearch(title: String, artist: String, durationSec: Int): List<LrcLine> {
  private fun fetchFromKuGou(title: String, artist: String): List<LrcLine> {
  private fun cleanSearchTerm(term: String): String {
  private fun parseLrc(lrcText: String): List<LrcLine> {

## app\src\main\java\com\deep\musicplayer\MainActivity.kt (44 KB)
  package com.deep.musicplayer
  class MainActivity : ComponentActivity() {
  fun updatePipParams(shouldAutoEnter: Boolean) {
  override fun onPictureInPictureModeChanged(
  override fun onUserLeaveHint() {
  override fun onCreate(savedInstanceState: Bundle?) {
  private fun applyHighRefreshRate() {
  override fun onResume() {
  private fun consumeIntentData(intent: Intent?) {
  override fun onNewIntent(intent: Intent) {
  fun AppleMusicRoot(controller: MediaController) {
  fun playTrack(track: Track, broadcast: Boolean = true) {
  private fun getLocalTrackFile(context: Context, track: Track): File? {

## app\src\main\java\com\deep\musicplayer\Models.kt (2.7 KB)
  package com.deep.musicplayer
  data class Track(
  data class Album(
  data class Artist(
  data class ArtistCatalog(
  data class RichSearchResult(
  enum class MusicSource(val displayName: String) {
  data class HomeItem(
  enum class ShelfStyle {
  data class HomeShelf(

## app\src\main\java\com\deep\musicplayer\MusicApp.kt (6.5 KB)
  package com.deep.musicplayer
  class MusicApp : Application(), ImageLoaderFactory {
  override fun onCreate() {
  private fun initNewPipeSafely() {
  override fun newImageLoader(): ImageLoader {
  companion object {

## app\src\main\java\com\deep\musicplayer\MusicRepository.kt (38.8 KB)
  package com.deep.musicplayer
  object MusicRepository {
  private fun getStreamKey(): ByteArray = byteArrayOf(0x33, 0x38, 0x33, 0x34, 0x36, 0x35, 0x39, 0x31)
  suspend fun getTrendingTracks(): List<Track> = withContext(Dispatchers.IO) {
  suspend fun getFeaturedAlbums(): List<Album> = withContext(Dispatchers.IO) {
  suspend fun getRealtimeYouTubeCharts(): List<Album> = withContext(Dispatchers.IO) {
  suspend fun getTrendingYouTubePlaylists(category: String? = null): List<Album> = withContext(Dispatchers.IO) {
  suspend fun search(query: String): List<Track> = withContext(Dispatchers.IO) {
  suspend fun searchRich(query: String): RichSearchResult = coroutineScope {
  suspend fun getArtistPageByNameOrId(artistName: String, artistId: String = ""): ParsedArtistPage? = coroutineScope {
  suspend fun getArtistCatalog(artistName: String): ArtistCatalog = coroutineScope {
  private fun fetchArtistsFromApi(url: String): List<Artist> {
  private fun fetchArtistInfo(url: String): Pair<String, String> {
  private fun fetchArtistPageDetails(url: String, artistName: String): Quadruple<List<Track>, List<Album>, List<Artist>, S...
  private data class Quadruple<A, B, C, D>(
  private fun fetchAlbumsFromApi(url: String): List<Album> {
  suspend fun resolveStream(songId: String): String? = withContext(Dispatchers.IO) {
  suspend fun resolveStreamForTrack(track: Track): String? = withContext(Dispatchers.IO) {
  suspend fun getGitHubPlaylist(playlistUrl: String): List<Track> = withContext(Dispatchers.IO) {
  suspend fun getAlbumObjectDetails(albumId: String): Album? = withContext(Dispatchers.IO) {
  suspend fun getAlbumDetails(albumId: String): List<Track> = withContext(Dispatchers.IO) {
  private suspend fun getUSTracksForPlaylist(albumId: String): List<Track> = withContext(Dispatchers.IO) {
  fun getUSPlaylists(genre: String): List<Album> {
  suspend fun getGenrePlaylists(genre: String): List<Album> = coroutineScope {
  suspend fun getAlbumTracks(albumId: String): List<Track> = getAlbumDetails(albumId)
  private fun fetchTracksFromApi(url: String, key: String): List<Track> {
  private fun extractArtistName(item: JSONObject): String {
  private fun parseArtistArray(arr: JSONArray?): String? {
  private fun parseStringOrArray(json: JSONObject?, key: String): String? {
  private fun cleanText(raw: String): String {
  private fun decryptMediaUrl(encryptedUrl: String): String? {
  private fun cleanApiResponse(raw: String): String {
  private fun cleanImageUrl(url: String): String {

## app\src\main\java\com\deep\musicplayer\NavigationItem.kt (1 KB)
  package com.deep.musicplayer
  sealed class Screen(val route: String, val title: String, val icon: ImageVector) {
  object ListenNow : Screen("listen_now", "Home", Icons.Rounded.Home)
  object Explore : Screen("explore", "Explore", Icons.Default.Explore)
  object Search : Screen("search", "Search", Icons.Default.Search)
  object Recap : Screen("recap", "Recap", Icons.Default.FavoriteBorder)
  object Library : Screen("library", "Library", Icons.Default.LibraryMusic)
  object Together : Screen("together", "Together", Icons.Default.Group)

## app\src\main\java\com\deep\musicplayer\NewPipeDownloaderImpl.kt (2.9 KB)
  package com.deep.musicplayer
  class NewPipeDownloaderImpl private constructor(
  companion object {
  override fun execute(request: Request): Response {

## app\src\main\java\com\deep\musicplayer\PersonalizedMixQueue.kt (0.7 KB)
  package com.deep.musicplayer
  class PersonalizedMixQueue(
  override suspend fun getInitialStatus(): Queue.Status = withContext(Dispatchers.IO) {
  override fun hasNextPage(): Boolean = true
  override suspend fun nextPage(): List<Track> = withContext(Dispatchers.IO) {

## app\src\main\java\com\deep\musicplayer\PiPActivity.kt (6.7 KB)
  package com.deep.musicplayer
  class PiPActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
  override fun onResume() {
  private fun enterPiPIfSupported() {
  override fun onStop() { super.onStop(); cleanup() }
  override fun onDestroy() { super.onDestroy(); cleanup() }
  private fun cleanup() {}
  companion object {
  private fun CompositionSurface() {

## app\src\main\java\com\deep\musicplayer\playback\AudioDspController.kt (2.4 KB)
  package com.deep.musicplayer.playback
  class AudioDspController(private val scope: CoroutineScope) {
  fun attachOrUpdate(
  private fun startDriftResetLoop(active: Boolean) {
  fun releaseEnhancer() {

## app\src\main\java\com\deep\musicplayer\playback\DualDeckCrossfadeController.kt (2.5 KB)
  package com.deep.musicplayer.playback
  class DualDeckCrossfadeController(
  fun crossfadeTo(
  fun cancelFade() {

## app\src\main\java\com\deep\musicplayer\playback\LyraDownloadService.kt (2.1 KB)
  package com.deep.musicplayer.playback
  class LyraDownloadService : DownloadService(
  override fun getDownloadManager(): DownloadManager =
  override fun getScheduler(): Scheduler =
  override fun getForegroundNotification(
  companion object {

## app\src\main\java\com\deep\musicplayer\playback\LyraMediaCache.kt (4.2 KB)
  package com.deep.musicplayer.playback
  object LyraMediaCache {
  private fun database(context: Context): StandaloneDatabaseProvider {
  fun getStreamCache(context: Context, maxSizeMb: Int): SimpleCache {
  fun getDownloadCache(context: Context): SimpleCache {
  fun buildPlaybackDataSourceFactory(
  fun getDownloadManager(
  fun clearStreamCacheBytes(context: Context, maxSizeMb: Int): Long {

## app\src\main\java\com\deep\musicplayer\playback\QueuePrewarmer.kt (3.3 KB)
  package com.deep.musicplayer.playback
  data class PrewarmedTrackData(
  class QueuePrewarmer(
  fun startMonitoring(
  fun get(trackId: String): PrewarmedTrackData? = readyCache.get(trackId)
  fun resetTrigger() {
  fun stop() {

## app\src\main\java\com\deep\musicplayer\PlaybackQualityManager.kt (0.2 KB)
  package com.deep.musicplayer
  object PlaybackQualityManager {

## app\src\main\java\com\deep\musicplayer\PlaybackService.kt (64.3 KB)
  package com.deep.musicplayer
  class PlaybackService : MediaLibraryService() {
  private fun applySkipSilence() {
  private fun buildCustomLayout(): List<CommandButton> {
  private fun updateCustomLayout() {
  private suspend fun ensureLibraryDataLoaded() {
  private fun <T> futureOf(block: suspend () -> T): ListenableFuture<T> {
  private fun <T> libraryFuture(block: suspend () -> LibraryResult<T>): ListenableFuture<LibraryResult<T>> =
  private fun newLoadControl(): DefaultLoadControl {
  private fun buildDeck(handleAudioFocus: Boolean): ExoPlayer {
  private fun deckListener(deck: ExoPlayer) = object : Player.Listener {
  override fun onCreate() {
  private fun resolveTrackUri(track: Track): String {
  private fun buildMediaItem(track: Track): MediaItem {
  private fun cancelPendingTransition() {
  private fun isDeviceOnline(): Boolean = try {
  private fun activeDurationMs(active: ExoPlayer, track: Track): Long {
  private fun maybeScheduleAutomix() {
  private fun armTransition(
  private fun startCrossfade(
  private fun cancelCrossfade() {
  private fun onTrackBecameActive(track: Track) {
  private fun prefetchUpcomingTracks() {
  private fun playTrackFromService(
  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
  override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? {
  override fun onTaskRemoved(rootIntent: Intent?) {
  override fun onDestroy() {
  companion object {

## app\src\main\java\com\deep\musicplayer\PlayerBottomSheet.kt (22.4 KB)
  package com.deep.musicplayer
  fun FullScreenPlayer(
  private fun AppleCapsuleProgressBar(
  private fun formatTime(ms: Long): String {

## app\src\main\java\com\deep\musicplayer\PlayerBottomUtilities.kt (8.9 KB)
  package com.deep.musicplayer
  fun PlayerBottomUtilities(
  fun openAudioOutputSwitcher(context: Context) {

## app\src\main\java\com\deep\musicplayer\PlaylistImporter.kt (4 KB)
  package com.deep.musicplayer
  object PlaylistImporter {
  data class ImportResult(
  suspend fun importFromUrl(urlOrQuery: String): ImportResult = withContext(Dispatchers.IO) {
  suspend fun importPlaylistFromUrl(urlOrQuery: String): Album? = withContext(Dispatchers.IO) {

## app\src\main\java\com\deep\musicplayer\PlaylistManager.kt (8.4 KB)
  package com.deep.musicplayer
  data class Playlist(
  object PlaylistManager {
  fun init(context: Context) {
  private fun loadPlaylists() {
  private fun persist() {
  fun createPlaylist(title: String): Playlist? {
  fun createPlaylistWithTracks(title: String, tracks: List<Track>): Playlist? {
  fun deletePlaylist(playlistId: String) {
  fun addTrackToPlaylist(playlistId: String, track: Track): Boolean {
  fun removeTrackFromPlaylist(playlistId: String, trackId: String) {
  fun syncFromYouTube(albums: List<Album>) {
  fun replaceSpotifyPlaylists(albums: List<Album>) {
  fun Playlist.toAlbum(): Album {

## app\src\main\java\com\deep\musicplayer\Queue.kt (0.6 KB)
  package com.deep.musicplayer
  interface Queue {
  suspend fun getInitialStatus(): Status
  fun hasNextPage(): Boolean
  suspend fun nextPage(): List<Track>
  data class Status(
  fun List<Track>.filterSafeTracks(): List<Track> {

## app\src\main\java\com\deep\musicplayer\QueueBottomSheet.kt (55.8 KB)
  package com.deep.musicplayer
  fun FluidQueueOverlay(
  fun QueueBottomSheet(
  fun QueueSheetContent(
  fun removeTrackById(id: String) {
  private fun formatQueueDuration(ms: Long): String {
  fun GlassQueueHeaderSection(
  fun GlassQueueTrackCard(
  private fun GlassQueueIconButton(
  private fun GlassQueueTogglePill(
  private fun GlassQueueMiniChip(
  fun InlineQueueContent(
  fun removeTrackById(id: String) {
  private fun RowScope.QueueToggleChip(
  private fun LyraQueueTrackCard(
  private fun InlineQueueHeader(
  private fun GlassSleepTimerDialog(

## app\src\main\java\com\deep\musicplayer\QueueManager.kt (16.5 KB)
  package com.deep.musicplayer
  object QueueManager {
  fun setQueue(queue: Queue) {
  fun setQueue(tracks: List<Track>, startIndex: Int = 0, title: String? = null) {
  fun jumpToIndex(index: Int) {
  fun jumpToTrack(track: Track) {
  private fun avoidIdentityShuffle(original: List<Track>, shuffled: List<Track>): List<Track> {
  fun toggleShuffle() {
  fun cycleRepeatMode(): Int {
  fun appendTracks(tracks: List<Track>) {
  fun clearUpcoming() {
  fun restoreState(
  fun addNext(track: Track) {
  fun addTracksNext(tracks: List<Track>) {
  fun addTrack(track: Track) {
  fun hasNext(): Boolean {
  fun hasPrevious(): Boolean = currentIndex > 0
  fun peekNext(): Track? {
  fun selectBestNextTrackForAutomix(): Track? {
  fun optimizeUpcomingQueueForAutomix(): Boolean {
  fun moveToNext(): Track? {
  fun moveToPrevious(): Track? {
  private fun checkAndTriggerAutoReplenish() {
  fun moveItem(fromIndex: Int, toIndex: Int) {
  fun moveTrack(fromIndex: Int, toIndex: Int) {
  fun removeAt(index: Int) {
  fun removeTrackAt(index: Int) {
  fun removeTrackAtWithSnapshot(index: Int): RemovedQueueItem? {
  fun restoreTrack(item: RemovedQueueItem): Int {
  data class RemovedQueueItem(

## app\src\main\java\com\deep\musicplayer\QueuePersistenceHelper.kt (1.5 KB)
  package com.deep.musicplayer
  object QueuePersistenceHelper {
  fun saveQueueState(context: Context, queue: List<Track>, currentIndex: Int, positionMs: Long) {
  data class SavedState(val queue: List<Track>, val currentIndex: Int, val positionMs: Long)
  fun loadQueueState(context: Context): SavedState? {

## app\src\main\java\com\deep\musicplayer\RecentlyPlayedManager.kt (2.3 KB)
  package com.deep.musicplayer
  object RecentlyPlayedManager {
  fun init(context: Context) {
  private fun loadFromPrefs() {
  private fun saveToPrefs() {
  fun addTrack(track: Track) {
  fun clearHistory() {

## app\src\main\java\com\deep\musicplayer\RecommendationEngine.kt (5.1 KB)
  package com.deep.musicplayer
  object RecommendationEngine {
  suspend fun getPersonalizedSuggestions(): List<Track> = coroutineScope {
  suspend fun generateArtistRadio(artistName: String): List<Track> = coroutineScope {

## app\src\main\java\com\deep\musicplayer\repomix-output.xml (1496.9 KB)

## app\src\main\java\com\deep\musicplayer\ResumeTracker.kt (1.7 KB)
  package com.deep.musicplayer
  object ResumeTracker {
  data class Snapshot(val trackId: String?, val positionMs: Long, val isPlaying: Boolean, val timestampMs: Long)
  fun save(ctx: Context, trackId: String?, posMs: Long, isPlaying: Boolean) {
  fun load(ctx: Context): Snapshot? {
  fun clear(ctx: Context) {
  private fun prefsOf(ctx: Context): SharedPreferences =

## app\src\main\java\com\deep\musicplayer\SearchHistoryManager.kt (1.4 KB)
  package com.deep.musicplayer
  object SearchHistoryManager {
  private fun getPrefs(context: Context): SharedPreferences {
  fun getHistory(context: Context): List<String> {
  fun addQuery(context: Context, query: String) {
  fun removeQuery(context: Context, query: String) {
  fun clearHistory(context: Context) {

## app\src\main\java\com\deep\musicplayer\SearchStateHolder.kt (0.3 KB)
  package com.deep.musicplayer
  object SearchStateHolder {

## app\src\main\java\com\deep\musicplayer\SearchSuggestionsRepository.kt (2 KB)
  package com.deep.musicplayer
  object SearchSuggestionsRepository {
  suspend fun getSuggestions(query: String): List<String> = withContext(Dispatchers.IO) {

## app\src\main\java\com\deep\musicplayer\SearchTabScreen.kt (53 KB)
  package com.deep.musicplayer
  private data class DiscoveryMoodTile(
  fun SearchTabScreen(
  fun commitQueryToHistory(raw: String) {
  private fun GlassDiscoveryBentoCard(
  private fun TopResultGlassCard(
  private fun GlassSearchSongRow(
  private fun GlassMediaCarousel(

## app\src\main\java\com\deep\musicplayer\SecurityManager.kt (2.8 KB)
  package com.deep.musicplayer
  object SecurityManager {
  fun isDebuggerAttached(): Boolean {
  fun isDeviceRooted(): Boolean {
  fun verifyApkSignature(context: Context): Boolean {
  fun runSecurityCheck(context: Context) {

## app\src\main\java\com\deep\musicplayer\service\AutomixCoordinator.kt (0.6 KB)
  package com.deep.musicplayer.service
  object AutomixCoordinator {
  fun isAutomixActive(): Boolean = SettingsManager.isAutomixEnabled
  fun calculateCrossfadeDurationMs(): Long {
  fun getPendingThresholdMs(): Long {

## app\src\main\java\com\deep\musicplayer\service\QueueController.kt (0.8 KB)
  package com.deep.musicplayer.service
  object QueueController {
  fun getNextTrack(): Track? {
  fun getPreviousTrack(): Track? {
  fun canSkipNext(): Boolean = getNextTrack() != null
  fun canSkipPrevious(): Boolean = getPreviousTrack() != null

## app\src\main\java\com\deep\musicplayer\SettingsBottomSheet.kt (10.3 KB)
  package com.deep.musicplayer
  fun SettingsBottomSheet(
  private fun SettingsRow(
  private fun AboutInfoRow(

## app\src\main\java\com\deep\musicplayer\SettingsManager.kt (21.8 KB)
  package com.deep.musicplayer
  enum class LyricDisplayMode {
  enum class LyricSourceProvider(val label: String) {
  object SettingsManager {
  fun updateMusicVideoEnabled(enabled: Boolean) {
  fun updateMusicVideoMaxHeight(height: Int) {
  fun toggleAutoVideoMode(enabled: Boolean) {
  fun isBatterySaverOn(context: Context): Boolean {
  fun updatePlaybackParameters(speed: Float, pitch: Float) {
  fun togglePureAmoledMode(enabled: Boolean) {
  fun updatePreferredQuality(quality: String) {
  fun init(context: Context) {
  fun toggleCrossfade(enabled: Boolean) {
  fun toggleAutomix(enabled: Boolean) {
  fun toggleSkipSilence(enabled: Boolean) {
  fun updateCrossfadeDuration(seconds: Int) {
  fun updateStreamClient(client: String) {
  fun toggleWifiOnlyStreaming(enabled: Boolean) {
  fun toggleNetworkQualityMonitor(enabled: Boolean) {
  fun updatePerSourceBandwidthKbps(kbps: Int) {
  fun updateQuality(quality: String) {
  fun togglePureAmoled(enabled: Boolean) {
  fun updateAlbumArtStyle(style: String) {
  fun updatePlayerStyle(style: PlayerStyle) {
  fun updateBackgroundEffect(effect: BackgroundEffect) {
  fun toggleVizualizer(enabled: Boolean) {
  fun toggleDynamicColorSurfaces(enabled: Boolean) {
  fun toggleReduceEffects(enabled: Boolean) {
  fun toggleImmersivePlayerArtwork(enabled: Boolean) {
  fun toggleVideoMode(enabled: Boolean) {
  fun setCrossfadeSeconds(seconds: Float) {
  fun toggleAutomixBestPart(enabled: Boolean) {
  fun toggleLoudnessNorm(enabled: Boolean) {
  fun setTargetLoudnessBoostDb(db: Float) {
  fun setPlaybackSpeed(speed: Float) {
  ... (+14 more)

## app\src\main\java\com\deep\musicplayer\SettingsScreen.kt (80.9 KB)
  package com.deep.musicplayer
  enum class SettingsPage {
  fun SettingsScreen(
  private fun MainSettingsHub(
  private fun AudioQualitySubPage(onBack: () -> Unit) {
  private fun NetworkSubPage(onBack: () -> Unit) {
  private fun RegionSubPage(onBack: () -> Unit) {
  private fun LyricsSubPage(onBack: () -> Unit) {
  private fun EqualizerSubPage(onBack: () -> Unit) {
  private fun PlaybackSubPage(
  private fun AppearanceSubPage(onBack: () -> Unit) {
  private fun StorageSubPage(onBack: () -> Unit) {
  private fun AboutSubPage(onBack: () -> Unit) {
  fun copyVersionInfo() {
  fun openGitHub() {
  private fun AboutFeatureBentoTile(
  private fun AboutSpecDivider() {
  private fun UpdateSubPage(onBack: () -> Unit) {
  private fun AboutDetailRow(label: String, value: String) {
  private fun SubPageLayout(
  internal fun AccountCard(
  internal fun SpotifyAccountCard() {
  internal fun SearchFieldRow(
  private class SettingsSearch(query: String) {
  fun matches(vararg keywords: String?): Boolean {
  private class SettingsGroupScope(
  class Entry(val divided: Boolean, val content: @Composable () -> Unit)
  fun row(vararg keywords: String?, divided: Boolean = true, content: @Composable () -> Unit) {
  private fun SearchableSettingsGroup(
  internal fun SettingsGroup(
  internal fun RowDivider() {
  internal fun SettingsRow(
  internal fun SwitchRow(
  internal fun SliderRow(
  internal fun SegmentedControl(
  ... (+2 more)

## app\src\main\java\com\deep\musicplayer\SingManager.kt (6.7 KB)
  package com.deep.musicplayer
  object SingManager {
  fun toggleSingMode(context: Context? = null) {
  fun setSingMode(enabled: Boolean, context: Context? = null) {
  fun updateVocalLevel(level: Float) {
  fun updateMicFeedbackVolume(volume: Float) {
  private fun startMicMonitoring(context: Context) {
  private fun stopMicMonitoring() {

## app\src\main\java\com\deep\musicplayer\SleepTimerManager.kt (1.8 KB)
  package com.deep.musicplayer
  object SleepTimerManager {
  fun start(mins: Int) {
  fun startTimer(mins: Int) = start(mins)
  fun startAfterTrack() {
  fun cancel() {
  fun stopTimer() = cancel()
  fun remainingMs(): Long? =

## app\src\main\java\com\deep\musicplayer\SpotifyRepository.kt (24.7 KB)
  package com.deep.musicplayer
  data class SpotifyHomeSection(
  object SpotifyRepository {
  private suspend fun getAccessToken(): String? = withContext(Dispatchers.IO) {
  suspend fun getFeaturedPlaylists(): List<Album> = withContext(Dispatchers.IO) {
  suspend fun getGenrePlaylists(category: String): List<Album> = withContext(Dispatchers.IO) {
  suspend fun getPlaylistTracks(playlistId: String): List<Track> = withContext(Dispatchers.IO) {
  private suspend fun getAlbumTracksPathfinder(albumId: String, token: String): List<Track> {
  private suspend fun fetchPlaylistTracksPathfinder(
  suspend fun getPlaylistTracksFromEmbedAndPathfinder(cleanId: String): Pair<String, List<Track>> = withContext(Dispatcher...
  private fun getFallbackSpotifyPlaylists(): List<Album> = listOf(
  suspend fun getHomeScreenSections(forceRefresh: Boolean = false): List<SpotifyHomeSection> =
  private suspend fun fetchHomeSectionsInternal(token: String): List<SpotifyHomeSection>? {
  private fun parseHomeRootJson(root: JSONObject): List<SpotifyHomeSection> {

## app\src\main\java\com\deep\musicplayer\SpotifyScreen.kt (20.4 KB)
  package com.deep.musicplayer
  fun SpotifyScreen(
  suspend fun refreshPlaylists(showResult: Boolean) {
  private fun LikedSongsCard(
  private fun SpotifyPlaylistCard(
  private fun EmptySpotifyLibrary(

## app\src\main\java\com\deep\musicplayer\StreamResolver.kt (13.8 KB)
  package com.deep.musicplayer
  data class ResolvedStream(
  class StreamSource(
  class StreamResolver(
  private class Entry(val stream: ResolvedStream, val validUntil: Long)
  fun peek(videoId: String): ResolvedStream? =
  suspend fun get(videoId: String): ResolvedStream? {
  fun prefetch(videoId: String) {
  fun invalidate(videoId: String) { cache.remove(videoId) }
  private suspend fun resolveUncached(videoId: String): ResolvedStream? = coroutineScope {
  private fun ResolvedStream.withMediaHeaders(): ResolvedStream =
  private suspend fun probe(stream: ResolvedStream): Boolean = withContext(Dispatchers.IO) {
  private fun validUntil(s: ResolvedStream): Long {
  private fun now() = System.currentTimeMillis()
  companion object {

## app\src\main\java\com\deep\musicplayer\SyncedLyricsView.kt (7.6 KB)
  package com.deep.musicplayer
  fun SyncedLyricsView(

## app\src\main\java\com\deep\musicplayer\TasteProfileManager.kt (8.8 KB)
  package com.deep.musicplayer
  data class TasteProfileSnapshot(
  data class TasteTrack(
  data class TasteSearch(
  private data class TasteProfileData(
  object TasteProfileManager {
  fun init(context: Context) = synchronized(lock) {
  fun recordSearch(query: String) = synchronized(lock) {
  fun recordSearchSelection(query: String, track: Track) = synchronized(lock) {
  fun recordTrackStarted(track: Track) = synchronized(lock) {
  fun recordListeningTime(track: Track, elapsedMs: Long) = synchronized(lock) {
  fun flush() = synchronized(lock) { persist() }
  fun markTrackNotForMe(track: Track) = synchronized(lock) {
  fun hideArtist(artist: String) = synchronized(lock) {
  fun recordTrackOutcome(track: Track, listenedMs: Long, furthestPositionMs: Long, durationMs: Long) =
  fun snapshot(): TasteProfileSnapshot = synchronized(lock) {
  private fun trimTracks() {
  private fun trimSearches() {
  private fun persistIfDue() {
  private fun persist() {

## app\src\main\java\com\deep\musicplayer\TitleCleaner.kt (3 KB)
  package com.deep.musicplayer
  object TitleCleaner {
  data class CleanResult(
  fun cleanYouTubeTitle(rawTitle: String, rawArtist: String): CleanResult {

## app\src\main\java\com\deep\musicplayer\TogetherSessionManager.kt (15.3 KB)
  package com.deep.musicplayer
  data class ChatMessage(
  data class TogetherSession(
  object TogetherSessionManager {
  fun createSession(userName: String): String {
  fun joinSession(userName: String, roomCodeInput: String): Boolean {
  private fun subscribeToRoomStream(roomCode: String, myName: String, myUserId: String, isHost: Boolean) {
  private fun publishToRelay(roomCode: String, payload: JSONObject) {
  private fun broadcastParticipantsList(participants: List<String>) {
  fun broadcastPlaybackState(track: Track, isPlaying: Boolean, seekPositionMs: Long) {
  fun sendMessage(sender: String, text: String, isSystem: Boolean = false) {
  fun addSystemMessage(text: String) {
  fun leaveSession() {

## app\src\main\java\com\deep\musicplayer\TogetherTabScreen.kt (28.2 KB)
  package com.deep.musicplayer
  fun TogetherTabScreen(

## app\src\main\java\com\deep\musicplayer\TrackOptionsMenu.kt (14 KB)
  package com.deep.musicplayer
  fun TrackOptionBottomSheet(

## app\src\main\java\com\deep\musicplayer\TransitionFilterProcessor.kt (3.6 KB)
  package com.deep.musicplayer
  class TransitionFilterProcessor : BaseAudioProcessor() {
  override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
  private fun updateCoeffs(fc: Float) {
  override fun queueInput(inputBuffer: ByteBuffer) {
  object TransitionFilters {
  fun register(player: Player, processor: TransitionFilterProcessor) {
  fun setCutoff(player: Player, hz: Float) {

## app\src\main\java\com\deep\musicplayer\ui\applemusic\AlbumScreen.kt (10.1 KB)
  package com.deep.musicplayer.ui.applemusic
  fun AlbumScreen(

## app\src\main\java\com\deep\musicplayer\ui\applemusic\AmbientGlassCanvas.kt (2.7 KB)
  package com.deep.musicplayer.ui.applemusic
  fun AmbientGlassCanvas(

## app\src\main\java\com\deep\musicplayer\ui\applemusic\AppleMusicChrome.kt (17.2 KB)
  package com.deep.musicplayer.ui.applemusic
  data class NavTab(
  fun GlassTabBar(
  fun FoldingTabBar(
  fun DetachedTabButton(
  fun GlassNowPlaying(

## app\src\main\java\com\deep\musicplayer\ui\applemusic\ArtistScreen.kt (20.8 KB)
  package com.deep.musicplayer.ui.applemusic
  fun ArtistScreen(
  fun SectionHeader(
  fun AlbumRowCard(
  fun SimilarArtistCard(
  private fun shareArtist(context: Context, artistName: String) {

## app\src\main\java\com\deep\musicplayer\ui\applemusic\AudioDspAndCacheSheet.kt (35.6 KB)
  package com.deep.musicplayer.ui.applemusic
  fun AudioDspAndCacheSheet(
  private fun AmoledGlassSectionCard(
  private fun DspToggleRow(
  private fun DspSliderRow(
  private fun GlassCardDivider() {
  private fun formatMbCap(mb: Int): String =
  private fun formatStorageBytes(bytes: Long): String {

## app\src\main\java\com\deep\musicplayer\ui\applemusic\DetailKit.kt (22.8 KB)
  package com.deep.musicplayer.ui.applemusic
  data class AppleTrack(
  fun AppleTrack.toTrack(): Track = Track(
  data class ArtistUi(
  data class AlbumUi(
  fun HeroImage(
  fun GlassCircleButton(
  fun DetailTopBar(
  fun ActionRow(
  private fun TonalCircle(icon: ImageVector, description: String, bg: Color, onClick: () -> Unit) {
  fun RecentAlbumTile(
  fun LatestReleaseTile(
  fun ExplicitBadge() {
  fun EqualizerBars(playing: Boolean, color: Color, modifier: Modifier = Modifier) {
  private fun Long.spaced(): String =
  fun ArtistSongRow(
  fun ArtistTrackRow(
  fun AlbumTrackRow(
  fun CenteredTitle(title: String, modifier: Modifier = Modifier) {

## app\src\main\java\com\deep\musicplayer\ui\applemusic\FoldState.kt (5.8 KB)
  package com.deep.musicplayer.ui.applemusic
  fun foldPhase(f: Float, start: Float, end: Float): Float {
  class FoldState {
  fun animateTo(
  fun settle(scope: CoroutineScope, target: Float = if (fraction > 0.45f) 1f else 0f) {
  fun snapTo(target: Float) {
  fun rememberFoldConnection(

## app\src\main\java\com\deep\musicplayer\ui\applemusic\FullScreenCanvasPlayer.kt (65.6 KB)
  package com.deep.musicplayer.ui.applemusic
  fun FullScreenCanvasPlayer(
  fun setLandscapeMode(landscape: Boolean) {
  private fun DarkAlbumArtBackdrop(
  private fun CenteredSharpArtworkCard(
  private fun SwipeSkipEdgeBadge(
  private fun TopCanvasCircleButton(
  private fun CanvasActionPill(
  private fun CanvasScrubberBlock(
  private fun formatCanvasTime(ms: Long): String {
  fun Context.findHostActivity(): Activity? {

## app\src\main\java\com\deep\musicplayer\ui\applemusic\GlassKit.kt (17.9 KB)
  package com.deep.musicplayer.ui.applemusic
  enum class GlassTier {
  data class GlassSpec(
  fun glassSpecFor(tier: GlassTier, accent: Color = Color(0xFFFA233B)): GlassSpec {
  fun Modifier.appGlass(
  fun Modifier.glass(
  fun Modifier.liquidGlassSurface(
  fun Modifier.listGlassCard(
  fun GlassCard(
  fun GlassSheetSurface(
  fun GlassDialogSurface(
  fun GlassPill(
  fun Modifier.glassSpecular(shape: Shape, strength: Float = 1f): Modifier = drawBehind {
  fun Modifier.innerShadow(shape: Shape, strength: Float = 1f): Modifier = drawBehind {
  fun Modifier.bouncyClick(onClick: () -> Unit): Modifier = composed {
  fun Modifier.bouncyClickable(
  fun Color.shade(value: Float, saturation: Float = 1f): Color {
  fun detailBackground(seed: Color): Brush = Brush.verticalGradient(

## app\src\main\java\com\deep\musicplayer\ui\applemusic\GlassSelectionPill.kt (5.4 KB)
  package com.deep.musicplayer.ui.applemusic
  class GlassPillMotion(
  fun animateTo(index: Int) {
  fun startDrag(step: Float) {
  fun dragTo(step: Float) {
  fun release(targetIndex: Int) {
  fun GlassSelectionPill(

## app\src\main\java\com\deep\musicplayer\ui\applemusic\HomeScreen.kt (59.1 KB)
  package com.deep.musicplayer.ui.applemusic
  fun Modifier.staticHomeGlass(
  data class FeaturedItem(
  private fun AmbientTint(pager: PagerState, featured: List<FeaturedItem>, modifier: Modifier = Modifier) {
  fun AppleMusicHomeScreenWrapper(
  fun PersonalSection.toHomeShelf(): HomeShelf = when (kind) {
  fun HomeScreen(
  private fun FeaturedCard(
  private fun PagerDots(pager: PagerState, modifier: Modifier = Modifier) {
  private fun Shelf(
  private fun VideosRow(shelf: HomeShelf, onOpenItem: (HomeItem) -> Unit) {
  private fun CardsRow(shelf: HomeShelf, onOpenItem: (HomeItem) -> Unit, size: Dp) {
  private fun ShelfCard(item: HomeItem, size: Dp, onClick: () -> Unit) {
  private fun SongsShelf(
  private fun SongRowItem(

## app\src\main\java\com\deep\musicplayer\ui\applemusic\LandscapeVideoHud.kt (18.7 KB)
  package com.deep.musicplayer.ui.applemusic
  fun LandscapeVideoHud(
  fun bumpHud() {
  fun LandscapeScrubberRow(
  fun CinemaGlassCircle(
  fun CinemaGlassPill(
  fun SeekBurstBadge() {
  fun formatLandscapeTime(ms: Long): String {

## app\src\main\java\com\deep\musicplayer\ui\applemusic\LiquidGlassQueueOverlay.kt (13.1 KB)
  package com.deep.musicplayer.ui.applemusic
  fun LiquidGlassQueueOverlay(

## app\src\main\java\com\deep\musicplayer\ui\applemusic\LyricMixRow.kt (3.2 KB)
  package com.deep.musicplayer.ui.applemusic
  sealed interface LyricMixState {
  object Idle : LyricMixState
  data class Building(val done: Int, val total: Int) : LyricMixState
  data class Ready(val links: Int, val songs: Int) : LyricMixState
  object NoLinks : LyricMixState
  fun BestPartMixRow(
  fun LyricMixRow(

## app\src\main\java\com\deep\musicplayer\ui\applemusic\NowPlayingHero.kt (0.7 KB)
  package com.deep.musicplayer.ui.applemusic
  enum class NowPlayingLayout { Card, Hero }
  fun NowPlaying(
  fun NowPlayingHero(

## app\src\main\java\com\deep\musicplayer\ui\applemusic\PlayerModels.kt (1.3 KB)
  package com.deep.musicplayer.ui.applemusic
  data class NextUp(val trackId: String, val title: String, val art: Any?)
  data class NowPlayingUi(
  data class NowPlayingActions(
  fun String?.hiRes(px: Int = 1200): String? {

## app\src\main\java\com\deep\musicplayer\ui\applemusic\PlaylistMenu.kt (10.6 KB)
  package com.deep.musicplayer.ui.applemusic
  class PlaylistMenuState {
  fun show() { isVisible = true }
  fun dismiss() { isVisible = false }
  fun rememberPlaylistMenuState() = remember { PlaylistMenuState() }
  fun PlaylistMenuHost(
  private fun PlaylistMenuItem(

## app\src\main\java\com\deep\musicplayer\ui\applemusic\QueueSwipeAndUndo.kt (11 KB)
  package com.deep.musicplayer.ui.applemusic
  fun SwipeableGlassQueueRow(
  fun QueueUndoToast(

## app\src\main\java\com\deep\musicplayer\ui\applemusic\SizedHomeArtImage.kt (1.6 KB)
  package com.deep.musicplayer.ui.applemusic
  fun SizedHomeArtImage(

## app\src\main\java\com\deep\musicplayer\ui\applemusic\SongMenu.kt (39.3 KB)
  package com.deep.musicplayer.ui.applemusic
  data class SongMenuContext(
  object MusicNavigator {
  data class SongMenuActions(
  class SongMenuState {
  fun show(t: Track) { track = t }
  fun dismiss() { track = null }
  fun rememberSongMenuState() = remember { SongMenuState() }
  fun SongMenuHost(
  fun runAction(action: (Track) -> Unit) {
  fun AppleMusicContextMenuPopover(
  private fun SongInfoPopupRow(label: String, value: String) {
  private fun MenuTopActionButton(
  private fun SideMenuItemRow(
  private fun SideMenuSeparator() {
  fun shareTrack(context: Context, track: Track) {

## app\src\main\java\com\deep\musicplayer\ui\applemusic\SpotifyCanvasStatusCard.kt (13 KB)
  package com.deep.musicplayer.ui.applemusic
  fun SpotifyCanvasStatusCard(

## app\src\main\java\com\deep\musicplayer\ui\applemusic\VideoQualityPickerOverlay.kt (14.2 KB)
  package com.deep.musicplayer.ui.applemusic
  fun VideoQualityPickerOverlay(
  fun VideoScaleModePickerOverlay(

## app\src\main\java\com\deep\musicplayer\ui\auth\SpotifyLoginDialog.kt (23.9 KB)
  package com.deep.musicplayer.ui.auth
  private fun hostMatches(uri: Uri?, suffixes: List<String>): Boolean {
  private fun isLoginHost(uri: Uri?) = hostMatches(uri, LOGIN_HOST_SUFFIXES)
  private class QuietWebChromeClient : WebChromeClient()
  private fun browserUserAgent(defaultAgent: String): String {
  fun clearSpotifyWebSession() {
  private fun openInSystemBrowser(context: Context, url: String) {
  fun SpotifyLoginDialog(

## app\src\main\java\com\deep\musicplayer\ui\auth\YtMusicLoginDialog.kt (8.5 KB)
  package com.deep.musicplayer.ui.auth
  fun YtMusicLoginDialog(

## app\src\main\java\com\deep\musicplayer\ui\component\AutoResizeText.kt (3 KB)
  package com.deep.musicplayer.ui.component
  fun AutoResizeText(
  data class FontSizeRange(

## app\src\main\java\com\deep\musicplayer\ui\component\PlayingIndicator.kt (3.5 KB)
  package com.deep.musicplayer.ui.component
  fun PlayingIndicator(
  fun PlayingIndicatorBox(

## app\src\main\java\com\deep\musicplayer\ui\components\AmbientBackground.kt (5.6 KB)
  package com.deep.musicplayer.ui.components
  enum class BackgroundEffect {
  fun AmbientBackground(

## app\src\main\java\com\deep\musicplayer\ui\components\AppleMusicAnimatedArtwork.kt (5.1 KB)
  package com.deep.musicplayer.ui.components
  fun AppleMusicAnimatedArtwork(

## app\src\main\java\com\deep\musicplayer\ui\components\AppleMusicFloatingDock.kt (4.4 KB)
  package com.deep.musicplayer.ui.components
  data class AppleNavItem(
  fun AppleMusicFloatingDock(

## app\src\main\java\com\deep\musicplayer\ui\components\AppleMusicFluidBackdrop.kt (4.2 KB)
  package com.deep.musicplayer.ui.components
  fun AppleMusicFluidBackdrop(

## app\src\main\java\com\deep\musicplayer\ui\components\AppleMusicTactileArtwork.kt (2.6 KB)
  package com.deep.musicplayer.ui.components
  fun AppleMusicTactileArtwork(

## app\src\main\java\com\deep\musicplayer\ui\components\FrostedTopBar.kt (5.8 KB)
  package com.deep.musicplayer.ui.components
  fun FrostedTopBar(

## app\src\main\java\com\deep\musicplayer\ui\components\GlassControls.kt (23.6 KB)
  package com.deep.musicplayer.ui.components
  fun GlassFilledButton(
  fun GlassOutlinedButton(
  fun RowScope.GlassControlButton(
  fun GlassCircleButton(
  fun GlassCard(
  fun ClickableGlassCard(
  fun GlassSegmentedButton(
  fun GlassSwitchRow(

## app\src\main\java\com\deep\musicplayer\ui\components\LongPressOrigin.kt (2.1 KB)
  package com.deep.musicplayer.ui.components
  data class HeldItem(
  object LongPressOrigin {
  fun record(title: String, subtitle: String, artworkUrl: String?) {
  fun consume(): HeldItem? {
  fun Modifier.longPressMenuClickable(

## app\src\main\java\com\deep\musicplayer\ui\components\SongListItem.kt (4.3 KB)
  package com.deep.musicplayer.ui.components
  fun SongListItem(

## app\src\main\java\com\deep\musicplayer\ui\components\StatsForNerdsOverlay.kt (14.6 KB)
  package com.deep.musicplayer.ui.components
  fun StatsForNerdsOverlay(
  private fun StatSectionHeader(title: String, accent: Color) {
  private fun StatRow(label: String, value: String) {
  private fun formatTime(ms: Long): String {

## app\src\main\java\com\deep\musicplayer\ui\components\StatusBarDissolve.kt (1.6 KB)
  package com.deep.musicplayer.ui.components
  fun Modifier.statusBarDissolve(

## app\src\main\java\com\deep\musicplayer\ui\components\TopFadeBlur.kt (2.4 KB)
  package com.deep.musicplayer.ui.components
  fun topBarHeight(): Dp {
  fun TopFadeBlur(
  fun Modifier.statusBarEdgeFade(

## app\src\main\java\com\deep\musicplayer\ui\components\WavySeekBar.kt (0.8 KB)
  package com.deep.musicplayer.ui.components
  fun WavySeekBar(

## app\src\main\java\com\deep\musicplayer\ui\lyrics\AppleMusicSyllableLine.kt (9.7 KB)
  package com.deep.musicplayer.ui.lyrics
  fun AppleMusicSyllableLine(
  private fun calculateCharacterProgress(line: SyllableLyricLine, currentPositionMs: Long): Float {

## app\src\main\java\com\deep\musicplayer\ui\lyrics\AppleMusicSyncedLyricsView.kt (6.7 KB)
  package com.deep.musicplayer.ui.lyrics
  fun AppleMusicSyncedLyricsView(
  fun ClassicLyricLine(

## app\src\main\java\com\deep\musicplayer\ui\lyrics\LyricAdjustBottomSheet.kt (5.3 KB)
  package com.deep.musicplayer.ui.lyrics
  fun LyricAdjustBottomSheet(

## app\src\main\java\com\deep\musicplayer\ui\lyrics\LyricsScreen.kt (27.1 KB)
  package com.deep.musicplayer.ui.lyrics
  fun LyricsScreen(
  private fun IsolatedSyllableLyricsHost(
  private fun SyncedLrcLyricsList(

## app\src\main\java\com\deep\musicplayer\ui\lyrics\LyricsShareCard.kt (6.7 KB)
  package com.deep.musicplayer.ui.lyrics
  object LyricsShareCard {
  suspend fun generateAndShareCard(
  private suspend fun fetchBitmap(context: Context, url: String): Bitmap? {
  private fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
  private fun ellipsize(text: String, paint: Paint, maxWidth: Float): String {

## app\src\main\java\com\deep\musicplayer\ui\onboarding\OnboardingScreen.kt (60.1 KB)
  package com.deep.musicplayer.ui.onboarding
  fun OnboardingScreen(
  fun ImmersivePageLayout(
  fun WelcomePage(pageOffsetProvider: () -> Float) {
  fun EcosystemPage(pageOffsetProvider: () -> Float) {
  fun FeatureListPage(pageOffsetProvider: () -> Float) {
  fun ThemeSelectionPage(
  fun NavigationStylePage(
  fun PreferencesPage(
  fun PermissionsPage(
  fun PermissionCard(
  fun SignInPage(
  fun FinishPage(
  fun SetupBottomBar(

## app\src\main\java\com\deep\musicplayer\ui\player\AndroidMusicVideo.kt (4.1 KB)
  package com.deep.musicplayer.ui.player
  internal fun AndroidMusicVideo(

## app\src\main\java\com\deep\musicplayer\ui\player\ApplePlayer.kt (14 KB)
  package com.deep.musicplayer.ui.player
  private fun formatPlayerTime(ms: Long): String {
  fun ApplePlayer(

## app\src\main\java\com\deep\musicplayer\ui\player\ArcProgressBarWide.kt (6.4 KB)
  package com.deep.musicplayer.ui.player
  fun ArcProgressBarWide(
  private fun arcFraction(

## app\src\main\java\com\deep\musicplayer\ui\player\AtmosphericBackground.kt (1.5 KB)
  package com.deep.musicplayer.ui.player
  fun AtmosphericBackground(

## app\src\main\java\com\deep\musicplayer\ui\player\CanvasArtworkPlayer.kt (21.1 KB)
  package com.deep.musicplayer.ui.player
  enum class CanvasContentMode { CROP, FIT_PORTRAIT }
  data class CanvasArtwork(
  object CanvasPlaybackLimits {
  object CanvasCache {
  fun getCache(context: Context): SimpleCache {
  fun dataSourceFactory(context: Context): DataSource.Factory {
  fun rememberIsForeground(): Boolean {
  fun CanvasArtworkPlayer(
  private fun TextureView.captureAt(
  private fun TextureView.applyContentTransform(
  private fun TextureView.setBottomFade(fraction: Float, bounds: IntSize, endPx: Float?) {
  private class AppliedLook {
  fun transformDiffers(
  fun fadeDiffers(fraction: Float, bounds: IntSize, endPx: Float?): Boolean {
  private class FadingBottomFrame(context: Context) : FrameLayout(context) {
  override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
  override fun dispatchDraw(canvas: Canvas) {
  private fun mimeTypeOf(url: String): String? {

## app\src\main\java\com\deep\musicplayer\ui\player\CanvasMetadataSanitizer.kt (3.3 KB)
  package com.deep.musicplayer.ui.player
  data class CleanCanvasMeta(
  object CanvasMetadataSanitizer {
  fun sanitize(rawTitle: String, rawArtist: String): CleanCanvasMeta {
  fun isSameTitle(a: String, b: String): Boolean {
  private fun normalizeForCompare(s: String): String =

## app\src\main\java\com\deep\musicplayer\ui\player\ChunkedRangeDataSource.kt (6.6 KB)
  package com.deep.musicplayer.ui.player
  data class RefreshedVideoStream(
  class ChunkedRangeDataSource(
  companion object {
  override fun addTransferListener(transferListener: TransferListener) {
  override fun open(dataSpec: DataSpec): Long {
  private fun openNextChunk(originalSpec: DataSpec): Long {
  override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
  private fun closeCurrentChunk() {
  override fun getUri(): Uri? = if (activeUrl.isNotBlank()) Uri.parse(activeUrl) else upstream.uri
  override fun close() {

## app\src\main\java\com\deep\musicplayer\ui\player\FluidBackground.kt (2.8 KB)
  package com.deep.musicplayer.ui.player
  fun FluidBackground(

## app\src\main\java\com\deep\musicplayer\ui\player\LoopingVideoCanvas.kt (21.9 KB)
  package com.deep.musicplayer.ui.player
  enum class VideoScaleMode(
  fun LoopingVideoCanvas(
  private fun applyVideoMatrix(
  fun fitRatio(targetRatio: Float) {
  private fun Context.findHostActivity(): Activity? {

## app\src\main\java\com\deep\musicplayer\ui\player\MusicVideoEngine.kt (11.4 KB)
  package com.deep.musicplayer.ui.player
  object MusicVideoEngine {
  enum class Status { IDLE, LOADING, READY, FAILED }
  private class Surface(val view: TextureView, val priority: Int)
  private fun top(): TextureView? = surfaces.lastOrNull { s -> surfaces.none { it.priority > s.priority } }?.view
  fun cleanVideoId(trackId: String): String =
  fun isVideoCapable(trackId: String): Boolean {
  fun setQuality(height: Int?) {
  fun attach(controller: Player?) {
  internal fun claim(view: TextureView, priority: Int, videoId: String = ""): () -> Unit {
  private fun ensurePlayer(context: Context): ExoPlayer = player ?: ExoPlayer.Builder(context)
  private fun repaint() {
  private fun wanted(): Song? {
  private fun refresh() {
  private suspend fun resolve(videoId: String, cap: Int): InnerTubeXResolver.VideoStream? {
  private fun load(videoId: String) {
  private fun unload() {
  private fun startSync() {
  private fun sync() {
  private fun seek(exo: ExoPlayer, positionMs: Long) {
  private fun setSpeed(exo: ExoPlayer, speed: Float) {

## app\src\main\java\com\deep\musicplayer\ui\player\MusicVideoModels.kt (2.3 KB)
  package com.deep.musicplayer.ui.player
  data class Song(
  object MusicOnlyPlayback {
  fun showsPicture(videoId: String): Boolean = true
  data class MusicVideoQualityUi(
  object InnerTubeXResolver {
  fun onVideoRefused() {}
  class VideoStream(
  suspend fun extractVideo(videoId: String, cap: Int, skip: Set<String>, ageRestricted: Boolean = false): VideoStream? =
  fun MediaItem.toSong(): Song {

## app\src\main\java\com\deep\musicplayer\ui\player\MusicVideoOverlay.kt (9.4 KB)
  package com.deep.musicplayer.ui.player
  private fun Context.findActivity(): Activity? = when (this) {
  fun MusicVideoOverlay(
  fun setFullScreen(fullScreen: Boolean) {
  private fun VideoTapArea(onTap: () -> Unit) {
  private fun VideoControlBar(

## app\src\main\java\com\deep\musicplayer\ui\player\NowPlaying.kt (0.6 KB)
  package com.deep.musicplayer.ui.player
  fun NowPlaying(

## app\src\main\java\com\deep\musicplayer\ui\player\PlayerActionRow.kt (2.5 KB)
  package com.deep.musicplayer.ui.player
  fun PlayerActionRow(

## app\src\main\java\com\deep\musicplayer\ui\player\PlayerStyle.kt (0.3 KB)
  package com.deep.musicplayer.ui.player
  enum class PlayerStyle(val label: String, val description: String) {

## app\src\main\java\com\deep\musicplayer\ui\player\PlayerUiState.kt (0.8 KB)
  package com.deep.musicplayer.ui.player
  data class PlayerUiState(
  interface PlayerActions {
  fun playPause()
  fun next()
  fun prev()
  fun seek(ms: Long)
  fun toggleShuffle()
  fun cycleRepeat()
  fun toggleLike()
  fun download()
  fun addToPlaylist()
  fun openLyrics()
  fun openQueue()
  fun collapse()

## app\src\main\java\com\deep\musicplayer\ui\player\PlayerViewModel.kt (3.5 KB)
  package com.deep.musicplayer.ui.player
  data class PlayerState(
  class PlayerViewModel(app: Application) : AndroidViewModel(app) {
  private fun syncMetadata(c: MediaController) {
  private fun startTicker() {
  fun togglePlay() {
  fun seekTo(ms: Long) {
  override fun onCleared() {

## app\src\main\java\com\deep\musicplayer\ui\player\RadialSongCarousel.kt (7.8 KB)
  package com.deep.musicplayer.ui.player
  fun RadialSongCarousel(

## app\src\main\java\com\deep\musicplayer\ui\player\styles\PlayerV10.kt (7.3 KB)
  package com.deep.musicplayer.ui.player.styles
  fun PlayerV10(
  private fun formatTime(ms: Long): String {

## app\src\main\java\com\deep\musicplayer\ui\player\styles\PlayerV8.kt (6.3 KB)
  package com.deep.musicplayer.ui.player.styles
  fun PlayerV8(
  private fun formatTime(ms: Long): String {

## app\src\main\java\com\deep\musicplayer\ui\player\styles\PlayerV9.kt (5 KB)
  package com.deep.musicplayer.ui.player.styles
  fun PlayerV9(

## app\src\main\java\com\deep\musicplayer\ui\player\VideoCanvasResolver.kt (6.1 KB)
  package com.deep.musicplayer.ui.player
  enum class PlayerVisualMode {
  data class ResolvedVideoCanvas(
  data class CanvasResolveOutcome(
  object VideoCanvasResolver {
  suspend fun resolveWithDiagnostics(

## app\src\main\java\com\deep\musicplayer\ui\player\VideoIdResolver.kt (1.4 KB)
  package com.deep.musicplayer.ui.player
  object VideoIdResolver {
  suspend fun resolve(trackId: String, title: String, artist: String): String? = withContext(Dispatchers.IO) {

## app\src\main\java\com\deep\musicplayer\ui\player\VideoQualityBottomSheet.kt (3.1 KB)
  package com.deep.musicplayer.ui.player
  data class VideoQualityOption(val label: String, val height: Int?)
  fun VideoQualityBottomSheet(

## app\src\main\java\com\deep\musicplayer\ui\player\VideoStreamResolver.kt (0.9 KB)
  package com.deep.musicplayer.ui.player
  object VideoStreamResolver {
  fun streams(videoId: String, maxHeight: Int = 720): Flow<ResolvedStream> = flow {

## app\src\main\java\com\deep\musicplayer\ui\recap\RecapScreen.kt (15.9 KB)
  package com.deep.musicplayer.ui.recap
  fun RecapScreen(
  private fun TabPill(
  private fun ReplayHolographicCard(summary: RecapSummary) {
  private fun TopArtistBadge(
  private fun RecapTrackItem(
  private fun shareRecapText(context: Context, summary: RecapSummary) {

## app\src\main\java\com\deep\musicplayer\ui\recap\RecapShareUtil.kt (4.8 KB)
  package com.deep.musicplayer.ui.recap
  object RecapShareUtil {
  fun shareRecapSummary(context: Context, summary: RecapSummary) {

## app\src\main\java\com\deep\musicplayer\ui\recap\ReplayCreditCard.kt (6.9 KB)
  package com.deep.musicplayer.ui.recap
  fun ReplayCreditCard(
  private fun EmbossedText(text: String, size: TextUnit) {

## app\src\main\java\com\deep\musicplayer\ui\settings\StylePicker.kt (6.4 KB)
  package com.deep.musicplayer.ui.settings
  fun PlayerStyleSelector(
  fun BackgroundEffectSelector(

## app\src\main\java\com\deep\musicplayer\ui\theme\Color.kt (0.3 KB)
  package com.deep.musicplayer.ui.theme

## app\src\main\java\com\deep\musicplayer\ui\theme\ColorEngine.kt (2.3 KB)
  package com.deep.musicplayer.ui.theme
  object ColorEngine {
  suspend fun extractSeedColor(trackId: String, bitmap: Bitmap?): Color = withContext(Dispatchers.Default) {
  fun ColorScheme.animated(): ColorScheme {
  fun Color.a(): Color = animateColorAsState(this, spec, label = "colorAnim").value

## app\src\main\java\com\deep\musicplayer\ui\theme\LiquidGlassKit.kt (2.7 KB)
  package com.deep.musicplayer.ui.theme
  fun Modifier.appleGlassSurface(

## app\src\main\java\com\deep\musicplayer\ui\theme\Motion.kt (2.8 KB)
  package com.deep.musicplayer.ui.theme
  object Motion {
  fun <T> iosSpring(response: Float, damping: Float): FiniteAnimationSpec<T> {
  fun <T> snappy(): FiniteAnimationSpec<T> = iosSpring(0.50f, 0.85f)
  fun <T> smooth(): FiniteAnimationSpec<T> = iosSpring(0.50f, 1.00f)
  fun <T> bouncy(): FiniteAnimationSpec<T> = iosSpring(0.50f, 0.70f)
  fun <T> interactive(): FiniteAnimationSpec<T> = iosSpring(0.15f, 0.86f)
  fun <T> springOffset(dampingRatio: Float = 0.55f, stiffness: Float = 220f): FiniteAnimationSpec<T> =
  fun <T> autoScroll(): FiniteAnimationSpec<T> = iosSpring(0.45f, 0.90f)
  fun <T> fade(durationMs: Int = 380): FiniteAnimationSpec<T> =
  fun <T> lyricFocus(): FiniteAnimationSpec<T> = iosSpring(0.48f, 0.87f)
  fun <T> lyricPlayhead(): FiniteAnimationSpec<T> =
  fun <T> lyricCascade(): FiniteAnimationSpec<T> = iosSpring(0.52f, 0.90f)
  fun rememberReduceMotion(): Boolean {

## app\src\main\java\com\deep\musicplayer\ui\theme\PlayerBackgroundColorUtils.kt (3.4 KB)
  package com.deep.musicplayer.ui.theme
  object PlayerBackgroundColorUtils {
  fun ensureComfortableColor(
  fun darkenColor(color: Color, factor: Float): Color {
  fun buildColoringStops(baseColor: Color): Array<Pair<Float, Color>> {
  fun buildBlurOverlayStops(colors: List<Color>): Array<Pair<Float, Color>> {
  fun buildBlurGradientStops(colors: List<Color>): Array<Pair<Float, Color>> {
  private fun defaultBlurOverlayStops(): Array<Pair<Float, Color>> = arrayOf(
  private fun Color.toHsv(): FloatArray {
  private fun FloatArray.toColor(): Color = Color(AndroidColor.HSVToColor(this))

## app\src\main\java\com\deep\musicplayer\ui\theme\PlayerColorExtractor.kt (6 KB)
  package com.deep.musicplayer.ui.theme
  object PlayerColorExtractor {
  suspend fun extractGradientColors(
  private fun enhanceColorVividness(color: Color, saturationFactor: Float = 1.4f): Color {
  private fun isSimilarColor(color1: Color?, color2: Color?): Boolean {
  private fun isSimilarToAny(color: Color, colors: List<Color>): Boolean {
  private fun hueShift(color: Color, degrees: Float): Color {
  private fun tuneColorForMesh(
  private fun isNearGray(color: Color): Boolean {

## app\src\main\java\com\deep\musicplayer\ui\theme\SpatialFlowComponents.kt (7.3 KB)
  package com.deep.musicplayer.ui.theme
  fun PixelExpressiveChip(
  fun GlassCard(
  fun GlassSurface(
  fun GlassPillButton(

## app\src\main\java\com\deep\musicplayer\ui\theme\SpatialFlowTheme.kt (0.6 KB)
  package com.deep.musicplayer.ui.theme
  object SpatialFlowColors {

## app\src\main\java\com\deep\musicplayer\ui\theme\SquircleShape.kt (1.3 KB)
  package com.deep.musicplayer.ui.theme
  class SquircleShape(val cornerRadius: Dp = 20.dp) : Shape {
  override fun createOutline(

## app\src\main\java\com\deep\musicplayer\ui\theme\Theme.kt (11.1 KB)
  package com.deep.musicplayer.ui.theme
  data class ThemeSeedPalette(
  fun LyraMusicTheme(
  fun ViMusicTheme(
  private fun animateColorScheme(targetColorScheme: ColorScheme): ColorScheme {
  private fun buildColorScheme(themeColor: Color, seedPalette: ThemeSeedPalette?, pureBlack: Boolean = false): ColorScheme...
  fun ColorScheme.pureBlack(apply: Boolean) = if (apply) copy(
  fun Bitmap.extractThemeColor(): Color {
  fun Bitmap.extractGradientColors(): List<Color> {
  private fun Int.toComposeColor(): Color = Color(this.toLong() and 0xFFFFFFFFL)
  override fun restore(value: Int): Color = value.toComposeColor()
  override fun SaverScope.save(value: Color): Int = value.toArgb()

## app\src\main\java\com\deep\musicplayer\ui\theme\Type.kt (2.3 KB)
  package com.deep.musicplayer.ui.theme

## app\src\main\java\com\deep\musicplayer\ui\utils\IosOverscroll.kt (7 KB)
  package com.deep.musicplayer.ui.utils
  private fun rubberBand(rawDistance: Float, containerPx: Float): Float {
  class IosOverscrollEffect : OverscrollEffect {
  override fun applyToScroll(
  override suspend fun applyToFling(
  private fun stopSettling() {
  private fun payDown(pull: MutableFloatState, delta: Float): Float {
  private suspend fun settle(pull: MutableFloatState, leftoverVelocity: Float) {
  fun rememberIosOverscrollEffect(): OverscrollEffect {

## app\src\main\java\com\deep\musicplayer\ui\video\VideoScreen.kt (7.5 KB)
  package com.deep.musicplayer.ui.video
  data class VideoItem(
  object VideoSearch {
  suspend fun search(query: String): List<VideoItem> = withContext(Dispatchers.IO) {
  private fun formatDuration(sec: Long): String {
  fun VideoScreen(
  fun runSearch(qToRun: String = query) {
  private fun VideoRow(video: VideoItem, onClick: () -> Unit) {

## app\src\main\java\com\deep\musicplayer\VocalAttenuatorAudioProcessor.kt (2.6 KB)
  package com.deep.musicplayer
  class VocalAttenuatorAudioProcessor : BaseAudioProcessor() {
  override fun isActive(): Boolean {
  override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
  override fun queueInput(inputBuffer: ByteBuffer) {

## app\src\main\java\com\deep\musicplayer\widget\LyraNowPlayingWidget.kt (6 KB)
  package com.deep.musicplayer.widget
  class LyraNowPlayingWidget : GlanceAppWidget() {
  override suspend fun provideGlance(context: Context, id: GlanceId) {
  private fun WidgetTransportIcon(
  class LyraWidgetControlAction : ActionCallback {
  override suspend fun onAction(
  class LyraNowPlayingWidgetReceiver : GlanceAppWidgetReceiver() {

## app\src\main\java\com\deep\musicplayer\widget\MusicAppWidgetProvider.kt (10.3 KB)
  package com.deep.musicplayer.widget
  class MusicAppWidgetProvider : AppWidgetProvider() {
  override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
  override fun onReceive(context: Context, intent: Intent) {
  companion object {

## app\src\main\java\com\deep\musicplayer\YouTubeIFrameManager.kt (4.4 KB)
  package com.deep.musicplayer
  object YouTubeIFrameManager {
  private fun getIFrameHtml(videoId: String): String {
  fun initWebView(context: Context): WebView {
  fun loadAndPlay(context: Context, videoId: String) {
  fun play() {
  fun pause() {
  fun seekTo(seconds: Float) {

## app\src\main\java\com\deep\musicplayer\YouTubeRadioQueue.kt (1.2 KB)
  package com.deep.musicplayer
  class YouTubeRadioQueue(
  override suspend fun getInitialStatus(): Queue.Status = withContext(Dispatchers.IO) {
  override fun hasNextPage(): Boolean = true
  override suspend fun nextPage(): List<Track> = withContext(Dispatchers.IO) {

## app\src\main\java\com\deep\musicplayer\YouTubeRepository.kt (27.7 KB)
  package com.deep.musicplayer
  object YouTubeRepository {
  fun init() {
  fun getHighResThumbnailUrl(url: String): String {
  suspend fun search(query: String): List<Track> = withContext(Dispatchers.IO) {
  suspend fun searchPlaylists(query: String): List<Album> = withContext(Dispatchers.IO) {
  suspend fun getExploreGenres(): List<GenreChip> = withContext(Dispatchers.IO) {
  suspend fun getGenreShelves(chip: GenreChip): List<InnerTubeShelf> = withContext(Dispatchers.IO) {
  suspend fun fetchInnerTubePlaylists(category: String): List<Album> =
  suspend fun getPlaylistDetails(playlistId: String): Album? = withContext(Dispatchers.IO) {
  suspend fun getPlaylistTracks(playlistId: String): List<Track> = withContext(Dispatchers.IO) {
  private fun installResolver() {
  fun resolveWithPiped(cleanId: String): ResolvedStream? {
  fun resolveWithNewPipe(cleanId: String): ResolvedStream? {
  private suspend fun fetchSpotifyTrackMetadata(spotifyId: String): Track? = withContext(Dispatchers.IO) {
  suspend fun resolveStream(videoId: String): String? =
  suspend fun resolveStreamDetails(videoId: String): ResolvedStream? = withContext(Dispatchers.IO) {
  fun prefetchStream(videoId: String) {
  fun invalidateStream(videoId: String) {
  fun resolveVideoWithNewPipe(cleanId: String, maxHeight: Int = 1080): InnerTubeXResolver.VideoStream? {
  suspend fun searchAndResolve(query: String): String? = withContext(Dispatchers.IO) {

## app\src\main\java\com\deep\project.xml (2045.8 KB)

## app\src\main\java\com\deep\repomix-output.xml (2049.7 KB)

## app\src\main\java\Eqextras.kt (0 KB)

## app\src\main\repomix-output.xml (2071.4 KB)

## app\src\main\res\layout\video_player_view.xml (0.4 KB)

## app\src\main\res\layout\widget_music_player.xml (8.4 KB)

## app\src\main\res\values\colors.xml (0.4 KB)

## app\src\main\res\values\strings.xml (0.1 KB)

## app\src\main\res\values\themes.xml (0.1 KB)

## app\src\main\res\xml\automotive_app_desc.xml (0.1 KB)

## app\src\main\res\xml\backup_rules.xml (0.5 KB)

## app\src\main\res\xml\data_extraction_rules.xml (0.5 KB)

## app\src\main\res\xml\lyra_widget_info.xml (0.3 KB)

## app\src\main\res\xml\music_app_widget_info.xml (0.4 KB)

## app\src\main\res\xml\provider_paths.xml (0.2 KB)

## app\src\test\java\com\deep\musicplayer\automix\AdvancedAutomixPlannerTest.kt (11.1 KB)
  package com.deep.musicplayer.automix
  class AdvancedAutomixPlannerTest {
  private fun track(
  private fun plan(current: TrackAnalysis, next: TrackAnalysis, advanced: Boolean) = planTransition(
  fun offLeavesEveryPlanAsItWas() {
  fun aPairThatCannotBeatMatchIsFilteredNotCut() {
  fun fallbackGestureIsStablePerPairButVariesAcrossPairs() {
  fun anInstrumentalFilterExitEchoesOnTheBeatWithRoomForTheTail() {
  fun twoVocalTracksOverrideRandomFallbackWithVocalSafeSweep() {
  fun aSlowerIncomingSongIsSpedUpToMatch() {
  fun aFasterIncomingSongDoesNotRetempoTheAudibleOutgoingDeck() {
  fun tempiMoreThanTenPercentApartAreNotBeatMatched() {
  fun aBlendNeverEchoes() {
  fun incomingSongAlwaysStartsFromBeginning() {
  fun anAdvancedOverlapIsWholeBars() {
  fun transitionPolicyDegradesWhenConfidenceFalls() {
  fun rawFadeMsMatchesPlannedFadeDurationForSlowTempo() {
  fun snappedDownbeatDoesNotExtendFadePastTrackEnd() {
  fun nonAdvancedDjFilterClampsIncomingRateToValidBounds() {

## app\src\test\java\com\deep\musicplayer\automix\AutomixCompatibilityAnalyzerTest.kt (3.8 KB)
  package com.deep.musicplayer.automix
  class AutomixCompatibilityAnalyzerTest {
  private fun mockAnalysis(id: String, bpm: Double, key: String, vocal: Double = 0.1): TrackAnalysis {
  fun testBpmScoringExactAndClose() {
  fun testBpmScoringHalfAndDoubleTime() {
  fun testCamelotKeyScoring() {
  fun testTransitionOverallScoring() {

## app\src\test\java\com\deep\musicplayer\automix\AutomixQueuePlannerTest.kt (1.8 KB)
  package com.deep.musicplayer.automix
  class AutomixQueuePlannerTest {
  private fun track(id: String, title: String, artist: String = "Artist"): Track {
  fun testSelectBestNextTrackSelectsHarmonicMatch() {
  fun testSortUpcomingQueueForAutomixBuildsSmoothSequence() {

## app\src\test\java\com\deep\musicplayer\automix\PcmTrackAnalyzerTest.kt (3.3 KB)
  package com.deep.musicplayer.automix
  class PcmTrackAnalyzerTest {
  fun learnsTempoAndKeyFromPlayedPcm() {
  fun reportsAnalysisTimesOnTheTrackTimelineAfterASeekOrCue() {

## app\src\test\java\com\deep\musicplayer\BestPartCalculatorTest.kt (0.6 KB)
  package com.deep.musicplayer
  class BestPartCalculatorTest {
  fun testParseHeatmap_emptyJsonReturnsNull() {
  fun testSnap_returnsTargetTimeWhenNoLines() {

## app\src\test\java\com\deep\musicplayer\ExampleUnitTest.kt (0.3 KB)
  package com.deep.musicplayer
  class ExampleUnitTest {
  fun addition_isCorrect() {

## app\src\test\java\com\deep\musicplayer\lyrics\EnhancedLrcParserTest.kt (1.1 KB)
  package com.deep.musicplayer.lyrics
  class EnhancedLrcParserTest {
  fun testParse_standardLrcLine() {
  fun testParse_syllableWordTimedLrc() {
  fun testParse_emptyOrInvalidLrc() {

## app\src\test\java\com\deep\musicplayer\StreamResolverTest.kt (1.3 KB)
  package com.deep.musicplayer
  class StreamResolverTest {
  fun mediaHeadersMatchAndroidVrUrlIdentity() {
  fun webRemixMediaHeadersIncludeOriginAndReferer() {
  fun urlsWithoutClientIdentityUseThePlaybackUserAgent() {

## app\src\test\java\com\deep\musicplayer\TitleCleanerTest.kt (1.6 KB)
  package com.deep.musicplayer
  class TitleCleanerTest {
  fun testCleanYouTubeTitle_stripsOfficialVideoAndTopic() {
  fun testCleanYouTubeTitle_extractsArtistAndTitleFromDashedFormat() {
  fun testCleanYouTubeTitle_removesBracketsAndExplicitTags() {
  fun testCleanYouTubeTitle_handlesUnknownArtistFallback() {

