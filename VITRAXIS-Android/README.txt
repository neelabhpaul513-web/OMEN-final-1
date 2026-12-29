VITRAXIS: NATIVE ANDROID ASSISTANT (Kotlin, AI service brain)
====================================================
BUILD THE APK (no coding, free):
 1. github.com > New repository > upload everything inside this folder (include the hidden .github folder).
 2. Actions tab > "Build NEEL APK"/"Build VITRAXIS APK" > Run workflow > wait 3-5 min.
 3. Open the finished run > download "VITRAXIS-apk" > unzip > install app-debug.apk on your phone ("Install unknown apps").
 (Or use Android Studio: open folder > Build > Build APK.)

FIRST RUN: open VITRAXIS > SETUP > add your AI access credential > Save secure connection
 > 1. allow Display over apps  > 2. (optional) enable "VITRAXIS auto-send" in Accessibility > 3. battery: Unrestricted
 > AWAKEN VITRAXIS > allow permissions.

COMMANDS (say "Vitraxis" first; for 15 seconds after a reply you can skip it):
 "Vitraxis, open WhatsApp"   (opens the real app, not a website)      "Vitraxis, open Instagram / Camera / Settings"
 "Vitraxis, set an alarm for 6:30 am"   "Vitraxis, timer for 10 minutes"
 "Vitraxis, call Rahul"   "Vitraxis, WhatsApp Rahul saying I will be late"   "Vitraxis, text Mom saying call me"
 "Vitraxis, who won the last IPL?" (live web research)   "Vitraxis, remember I wake up at 6"   "Vitraxis, goodbye"
 Incoming call: VITRAXIS announces the caller; say "answer" or "decline".

NOTES: Untested build (no Android SDK where it was written). The voice is a deep, slow, low-pitched text-to-speech voice in
Vitraxis's style, not the actual Valorant voice recordings. Wake word variants are in VitraxisService.kt (val wake).

VS CODE / npm USERS
 package.json only wraps the Gradle build; "npm install" has nothing to download. Android libraries are fetched by Gradle.
 Needs on your computer: JDK 17, Android SDK (install Android Studio once), and Gradle 8.7 (gradle.org) in PATH.
 Create local.properties containing:  sdk.dir=C:\\Users\\YOU\\AppData\\Local\\Android\\Sdk   (Mac/Linux: path to your Android SDK)
 Then:  npm run setup   (once)   |   npm run build   -> app/build/outputs/apk/debug/app-debug.apk   |   npm run install:phone (USB debugging on)
 No computer setup wanted? Use the GitHub Actions build instead (see above).

V2: chat box, web-search toggle (magnifier), voice on/off (speaker), clear chat. App is signed with a fixed key so later updates install over it. FIRST time: uninstall the old VITRAXIS, then install this one.

V3 VOICE: tap the mic button (next to the chat box) to speak one command WITHOUT saying "Vitraxis". The status line shows "HEARD: ..." so you can see what VITRAXIS understood.
"Search for X", "look up X", "google X" always run a web search. SETUP has a switch to turn the wake word OFF (it then answers everything it hears).

V4: new logo; ALARMS/TIMERS now go into your phone's Clock app (needs SETUP step 1 "display over apps", or keep VITRAXIS open on screen);
 smoother animation; round icon buttons; HISTORY button keeps every question you asked (CLEAR only clears the chat, not history).

V5: the mic button now SEARCHES THE WEB for anything that is not a phone command (open/alarm/call/message). Questions spoken to 'Vitraxis' also search.

V6: new animated AWAKEN button (glow, morphs to red 'SEND ME BACK' with a green online dot); greeting no longer repeats in chat; softer orb glow.

V7: fixed the AWAKEN button body being see-through.

V8: new gothic logo + wordmark; PHOTO button (ask the AI about a picture, uses a AI service vision model); IMAGE SEARCH ('show pictures of X', Wikimedia Commons);
 tougher mic loop (error handling, watchdog, more wake-word spellings incl. 'aman', smart wake); 'call X and put it on speaker'; fuzzy contact matching.

V9: NOTES SCANNER. Attach up to 5 photos (pages of handwritten/printed notes) with the photo button, then tap Read text / Summarize / Key points / Quiz me, or ask your own question.
 Uses a AI service vision model; if your key has none, it falls back to offline OCR (ML Kit) on the phone and analyses that text.

V9.1: versionCode now = GitHub run number so every build counts as a newer update; APK trimmed to arm64 + armv7 (smaller).

V10: references (source links) under web answers + Google link; read any website link you paste; image GENERATION ('create an image of ...', free AI service service) with Save to gallery;
 instant time/date/battery answers; permission checklist (SETUP > Check all permissions); title no longer overlaps the orb.

V10.1: fixed build error (missing DateFormat import) and text escapes.

V11: HEY VITRAXIS from anywhere (floating glass panel with Vitraxis's face over any app; says "What can I do for you, sir?"); needs SETUP > allow display over apps + AWAKEN VITRAXIS.
 New voice/phone controls: flashlight, volume, media play/pause/next, notes, navigate, play on YouTube/Spotify, wifi/bluetooth settings, time/date/battery.
 Chat is now transparent glass (slider in SETUP) so Vitraxis's face shows through. Background = black wind waves video, 1440x2560 (2K), looping; toggle in SETUP.
 After a phone restart a notification appears: tap it to awaken VITRAXIS again.

V12: NEW LAYOUT (AI service-style). Menu (top-left) opens a side drawer: Chats, Notes, Share a file, Settings, Recents history, avatar and New chat.
 Awaken button is the round power button at the top-right. Chat box is a single card: + (photos, files, web search, spoken replies, create image), mode chip, mic (dictate), waveform/send.
 All settings are on their own Settings screen. Share any PDF, Word, PowerPoint, text or photo to VITRAXIS from another app (Share > VITRAXIS) or use + > Files.
 HEY VITRAXIS: now uses an offline detector (Vosk). First time you awaken VITRAXIS it offers a ~40 MB model download. Then say "Hey Vitraxis" in any app.

V12.1: added 'Hey Vitraxis' / 'Hey Vitraxis' as wake phrases (the phone often mishears Vitraxis). Mic errors now retry quietly with back-off, switch language/offline mode automatically, and the offline detector retries instead of giving up.

V12.2: photo analysis finds a model that accepts images (tries several, remembers the one that works), retries on AI service rate limits, sends big multi-page notes one page at a time, and offline OCR now reads each photo twice (normal + contrast boosted). Errors now show both the vision error and the offline-reading error.

V13:
 HISTORY: menu > History opens a full screen with EVERY question, search, photo, document and command (time, type, your question and VITRAXIS's answer),
  search box, type filters, tap to read/copy/delete/ask again. Recents in the menu shows the latest 40. Clearing the chat never deletes history.
 CAMERA: + > Camera (or say "camera search"). Take a photo, tap "Search this photo": VITRAXIS says what it is, searches the web and lists references
  plus a Google Images link. The same photo can also be read as notes (Read text / Summarize / Key points / Quiz me).
 PHARMA RESEARCH: tap the mode chip (Chat > Web search > Pharma research), or say "full research on metformin", "pharma research ...", or just ask a drug/disease question.
  VITRAXIS plans the search, pulls papers from PubMed, trials from ClinicalTrials.gov and the FDA drug label, then writes a structured brief
  (summary, mechanism, clinical evidence, dosing per label, adverse effects, interactions, regulatory status, gaps) with numbered references you can tap.

V14 PHARMA RESEARCH (all sources report whether they worked):
 Literature and regulatory: PubMed (real XML parsing, evidence-first search, retry queries, study type tags), ClinicalTrials.gov (broad search, phase/status/enrolment/sponsor/primary outcomes + posted results),
  openFDA label (explicit OR search, alternative drug names), DailyMed (second official label source + cross-check).
 Molecular tools (say these in any mode): "structure of aspirin" (PubChem data + 2D picture), "ADMET of metformin" (rule-based estimate, clearly labelled),
  "targets of imatinib" / "drug-target interaction imatinib" (ChEMBL mechanisms + measured potency), "dock metformin with AMPK" (docking PREPARATION: ligand SDF, best PDB structures, known potency, step-by-step; no fake scores),
  "screen aspirin, ibuprofen, naproxen" (drug-likeness ranking), "compounds active against EGFR" (potent compounds from ChEMBL).
 Source validation: every statement must cite a numbered source; uncited statements are tagged [unverified], invalid citation numbers become [?], and a citation check line is added.
 References show PMID / NCT / label dates, tappable links and the retrieval date. If every database fails you are told, and the answer is marked not source-validated.

V15 DASHBOARDS: menu > Dashboards opens a hub with 7 new screens + History + Settings.
 1 Pharma Research: live status of PubMed, ClinicalTrials.gov, openFDA, DailyMed, PubChem, ChEMBL; evidence chart, papers, trials, label, molecule, targets; button for the full cited AI brief.
 2 AI Drug Discovery: target > most potent ChEMBL compounds ranked by potency and drug-likeness > RCSB 3D structures > docking guide.
 3 Molecular Structure Viewer: 2D picture, rotating 3D model (needs internet for the 3D library), properties, rule-based ADMET.
 4 Drug Comparison: 2-4 drugs side by side with an AI summary written only from the table.
 5 Clinical Trial Analytics: phase, status, year, sponsor charts, enrolment, posted results, notable studies.
 6 Voice Control: status, live log, wake model download, switches, pitch/speed, mic test, command list.
 7 Image Gallery: generated images (with prompts), molecule pictures, photos; create, save, share, delete.

V16 (built from the uploaded VITRAXIS-final-1 project): cooler UI.
 - Animated aurora background with floating stars behind Dashboards, History and Settings; glass cards; glowing title rule.
 - Dashboards hub redesigned: pulsing Vitraxis face + colourful gradient tiles with press animation.
 - Chat: new bubbles slide in; the chat box glows blue when listening, violet when thinking, white when speaking; "Dashboards" added to the + menu.
 - The extra ResearchLabActivity in the upload was a simplified duplicate of Pharma Research, was not linked anywhere, and is replaced by the full dashboards, so it is not included.

V17 PLAY PROTECT FRIENDLY: Google Play Protect (Enhanced Fraud Protection) blocks side-loaded apps that ask for risky permissions.
 Removed: the Accessibility service (WhatsApp auto-press of Send), SEND_SMS and READ_CALL_LOG.
 Now: WhatsApp and SMS messages open ready to send (you press Send); incoming-call announcements cannot read the caller's number (no call-log permission), but answer/decline by voice still works.

V18:
 FOLLOW-UP QUESTIONS: under every answer VITRAXIS shows 3 tappable follow-up questions (only the newest set stays). Tap one to ask it. Turn off in Settings > Appearance.
 RESEARCH PAPER: say or type "write a research paper on <topic>" (also "review article", "literature review", "term paper"; add "detailed" for longer, "short" for shorter).
  VITRAXIS collects sources (several PubMed queries, ClinicalTrials.gov, openFDA, DailyMed, PubChem, ChEMBL), writes Abstract, Keywords, Introduction, Background, Methods (the real search it ran),
  Results (clinical evidence, trial landscape, safety/regulatory), Discussion, Limitations, Conclusion, two tables and numbered references, then checks citations.
  A card appears with Open (.docx) and Share: the Word file is editable. Takes a few minutes (it paces itself around AI service limits). Also a button in Dashboards > Pharma Research.

V20: CHATS. Every question opens its own chat screen, saved in History until you delete it (Settings > "New chat for every question" can be turned off).
 - Tap a chat in History or in the side menu (Chats) to reopen it and carry on; the assistant remembers that chat only.
 - "Ask again": tap one of your own question bubbles, or use "Ask again" in History. It opens a NEW chat, the old one stays.
 - Follow-up chips stay in the same chat. Commands (alarms, calls, torch...) do not open a new chat.
 - Delete: long-press a chat in the side menu, or Delete in History, or Settings > Delete current chat / Delete ALL.
 - Earlier questions from before this update are converted into saved chats on first start.

V21: follow-up questions now stay in the SAME chat (the assistant remembers the whole chat, including photo and document answers).
 A new chat starts only when you tap "New chat" in the side menu, or use "Ask again". Settings > "New chat for every question" is OFF by default; turn it on for one chat per question.

V22: FILES. Ask VITRAXIS to make a PDF, Word document (.docx), PowerPoint (.pptx) or Excel sheet (.xlsx):
 "make a presentation on antibiotics", "make an excel sheet of lab stock", "make a pdf about vitamins", "make a word document about gout".
 "make a docx file" / "convert this to pdf" with no topic turns the last answer in the chat into a file.
 "write a research paper on X as a pdf" gives the cited Word paper and a PDF copy.
 The file appears as a card: Open, Share, Save (to Downloads/VITRAXIS). Files are built on the phone; only the content writing uses the AI.

V23: PICTURES like ChatGPT / AI service.
 - Short requests are rewritten into a detailed picture description first (turn off in Settings > Image creation).
 - The shape (portrait / landscape / square) is chosen from your words; pictures are shown uncropped; tap one to open it.
 - Under each picture: Another (new variation), Prompt (see and edit the description, then redraw), Save, Share, plus ideas like "Make it anime style".
 - Say "make it darker", "add a dragon", "same but at night" right after a picture and VITRAXIS changes that picture.
 - Free mode: shared AI service service (768 px, small logo, one picture about every 45 seconds). With a free AI service key (Settings > Image creation): 1024 to 1536 px, no logo, up to 4 variations, model choice (flux, gptimage, nanobanana...).
