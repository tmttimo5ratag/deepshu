#!/usr/bin/env python3
"""Sisipkan 23 string yang hilang ke tiap locale app/src/main/res/values-*/strings.xml.

Sumber: values/strings.xml (English). Terjemahan ditulis tangan per locale,
memakai terminologi yang sudah dipakai file locale tersebut (mis. subagents_title).
Placeholder %1$d / %2$d / %1$s dipertahankan persis.
"""
import re
import sys
from pathlib import Path

ROOT = Path("app/src/main/res")

# kunci -> terjemahan per locale. Urutan & isi mengikuti values/strings.xml.
T = {
    "ar": {
        "subagents_count": "قيد العمل: %1$d من %2$d",
        "subagents_count_no_limit": "قيد العمل: %1$d",
        "subagents_started": "بدأ %1$s",
        "settings_update_no_release": "لم يُنشر أي إصدار بعد.",
        "preset_mode_active": "الوضع النشط",
        "preset_mode_locked": "يثبّت المشغّل الوضع بعد بدء الجلسة. ابدأ جلسة جديدة لاختيار وضع آخر.",
        "preset_new_default_title": "الوضع للجلسات الجديدة",
        "preset_new_default_hint": "الوضع الذي تتبعه الجلسة التي تبدأها دون اختيار.",
        "preset_new_default_always": "دائمًا الوضع الافتراضي",
        "preset_new_default_last": "وضع الجلسة الأخيرة",
        "preset_new_default_last_workspace": "آخر وضع في المشروع نفسه",
        "preset_new_default_failed": "لم يقبل المشغّل هذا الاختيار.",
        "preset_new_default_unavailable": "هذا المشغّل لا يحتفظ بوضع افتراضي للجلسات الجديدة.",
        "quota_compact_day": "ي",
        "quota_compact_hour": "س",
        "quota_compact_minute": "د",
        "quota_compact_session": "5س",
        "quota_compact_week": "أسبوع",
        "security_entry_title": "تنبيه أمني",
        "security_entry_body": "تتطلب هذه الإعدادات المسبقة قراءة تنبيهها الأمني وقبوله قبل استخدامها.",
        "security_entry_confirm": "أفهم وأوافق",
        "security_entry_cancel": "إلغاء",
        "security_entry_waiting": "في انتظار فترة القراءة…",
    },
    "bn": {
        "subagents_count": "কাজ চলছে: %2$d এর মধ্যে %1$d",
        "subagents_count_no_limit": "কাজ চলছে: %1$d",
        "subagents_started": "%1$s শুরু হয়েছে",
        "settings_update_no_release": "এখনও কোনো রিলিজ প্রকাশিত হয়নি।",
        "preset_mode_active": "সক্রিয় মোড",
        "preset_mode_locked": "সেশন শুরু হলে হারনেস মোডটি স্থির করে দেয়। অন্য মোড বেছে নিতে নতুন সেশন শুরু করুন।",
        "preset_new_default_title": "নতুন সেশনের জন্য মোড",
        "preset_new_default_hint": "কোনো মোড না বেছে নিয়ে শুরু করা সেশন যে মোড অনুসরণ করবে।",
        "preset_new_default_always": "সর্বদা ডিফল্ট মোড",
        "preset_new_default_last": "শেষ সেশনের মোড",
        "preset_new_default_last_workspace": "একই প্রজেক্টে শেষ মোড",
        "preset_new_default_failed": "হারনেস এই পছন্দটি গ্রহণ করেনি।",
        "preset_new_default_unavailable": "এই হারনেস নতুন সেশনের জন্য ডিফল্ট রাখে না।",
        "quota_compact_day": "দি",
        "quota_compact_hour": "ঘ",
        "quota_compact_minute": "মি",
        "quota_compact_session": "৫ঘ",
        "quota_compact_week": "সপ্তাহ",
        "security_entry_title": "নিরাপত্তা বিজ্ঞপ্তি",
        "security_entry_body": "এই প্রিসেট ব্যবহার করার আগে এর নিরাপত্তা বিজ্ঞপ্তি পড়ে গ্রহণ করতে হবে।",
        "security_entry_confirm": "আমি বুঝেছি এবং সম্মত",
        "security_entry_cancel": "বাতিল",
        "security_entry_waiting": "পড়ার সময়ের জন্য অপেক্ষা করা হচ্ছে…",
    },
    "es": {
        "subagents_count": "Trabajando: %1$d de %2$d",
        "subagents_count_no_limit": "Trabajando: %1$d",
        "subagents_started": "Iniciado %1$s",
        "settings_update_no_release": "Todavía no se ha publicado ninguna versión.",
        "preset_mode_active": "Modo activo",
        "preset_mode_locked": "El harness fija un modo una vez iniciada la sesión. Inicia una sesión nueva para elegir otro.",
        "preset_new_default_title": "Modo para sesiones nuevas",
        "preset_new_default_hint": "Qué modo sigue una sesión que inicias sin elegir uno.",
        "preset_new_default_always": "Siempre el modo predeterminado",
        "preset_new_default_last": "El modo de la última sesión",
        "preset_new_default_last_workspace": "El último modo en el mismo proyecto",
        "preset_new_default_failed": "El harness no aceptó esa elección.",
        "preset_new_default_unavailable": "Este harness no guarda un modo predeterminado para sesiones nuevas.",
        "quota_compact_day": "d",
        "quota_compact_hour": "h",
        "quota_compact_minute": "m",
        "quota_compact_session": "5h",
        "quota_compact_week": "sem",
        "security_entry_title": "Aviso de seguridad",
        "security_entry_body": "Este preset requiere que leas y aceptes su aviso de seguridad antes de usarlo.",
        "security_entry_confirm": "Entiendo y acepto",
        "security_entry_cancel": "Cancelar",
        "security_entry_waiting": "Esperando el periodo de lectura…",
    },
    "fr": {
        "subagents_count": "En cours : %1$d sur %2$d",
        "subagents_count_no_limit": "En cours : %1$d",
        "subagents_started": "Démarré %1$s",
        "settings_update_no_release": "Aucune version n'a encore été publiée.",
        "preset_mode_active": "Mode actif",
        "preset_mode_locked": "Le harness verrouille un mode dès qu'une session a démarré. Démarrez une nouvelle session pour en choisir un autre.",
        "preset_new_default_title": "Mode des nouvelles sessions",
        "preset_new_default_hint": "Le mode suivi par une session démarrée sans en choisir un.",
        "preset_new_default_always": "Toujours le mode par défaut",
        "preset_new_default_last": "Le mode de la dernière session",
        "preset_new_default_last_workspace": "Le dernier mode dans le même projet",
        "preset_new_default_failed": "Le harness n'a pas accepté ce choix.",
        "preset_new_default_unavailable": "Ce harness ne conserve pas de mode par défaut pour les nouvelles sessions.",
        "quota_compact_day": "j",
        "quota_compact_hour": "h",
        "quota_compact_minute": "min",
        "quota_compact_session": "5h",
        "quota_compact_week": "sem",
        "security_entry_title": "Avis de sécurité",
        "security_entry_body": "Ce preset exige que vous lisiez et acceptiez son avis de sécurité avant de pouvoir l'utiliser.",
        "security_entry_confirm": "Je comprends et j'accepte",
        "security_entry_cancel": "Annuler",
        "security_entry_waiting": "En attente du temps de lecture…",
    },
    "hi": {
        "subagents_count": "कार्यरत: %2$d में से %1$d",
        "subagents_count_no_limit": "कार्यरत: %1$d",
        "subagents_started": "%1$s शुरू हुआ",
        "settings_update_no_release": "अभी तक कोई रिलीज़ प्रकाशित नहीं हुई है।",
        "preset_mode_active": "सक्रिय मोड",
        "preset_mode_locked": "सेशन शुरू होने के बाद हार्नेस मोड स्थिर कर देता है। दूसरा मोड चुनने के लिए नया सेशन शुरू करें।",
        "preset_new_default_title": "नए सेशन के लिए मोड",
        "preset_new_default_hint": "बिना मोड चुने शुरू किया गया सेशन किस मोड का अनुसरण करेगा।",
        "preset_new_default_always": "हमेशा डिफ़ॉल्ट मोड",
        "preset_new_default_last": "पिछले सेशन का मोड",
        "preset_new_default_last_workspace": "उसी प्रोजेक्ट का पिछला मोड",
        "preset_new_default_failed": "हार्नेस ने यह चयन स्वीकार नहीं किया।",
        "preset_new_default_unavailable": "यह हार्नेस नए सेशन के लिए डिफ़ॉल्ट नहीं रखता।",
        "quota_compact_day": "दि",
        "quota_compact_hour": "घं",
        "quota_compact_minute": "मि",
        "quota_compact_session": "5घं",
        "quota_compact_week": "सप्ताह",
        "security_entry_title": "सुरक्षा सूचना",
        "security_entry_body": "इस प्रीसेट का उपयोग करने से पहले इसकी सुरक्षा सूचना पढ़कर स्वीकार करनी होगी।",
        "security_entry_confirm": "मैं समझता हूँ और सहमत हूँ",
        "security_entry_cancel": "रद्द करें",
        "security_entry_waiting": "पढ़ने की अवधि की प्रतीक्षा हो रही है…",
    },
    "pt": {
        "subagents_count": "Trabalhando: %1$d de %2$d",
        "subagents_count_no_limit": "Trabalhando: %1$d",
        "subagents_started": "Iniciado %1$s",
        "settings_update_no_release": "Nenhuma versão foi publicada ainda.",
        "preset_mode_active": "Modo ativo",
        "preset_mode_locked": "O harness fixa um modo assim que uma sessão começa. Inicie uma nova sessão para escolher outro.",
        "preset_new_default_title": "Modo para novas sessões",
        "preset_new_default_hint": "Qual modo uma sessão iniciada sem escolha segue.",
        "preset_new_default_always": "Sempre o modo padrão",
        "preset_new_default_last": "O modo da última sessão",
        "preset_new_default_last_workspace": "O último modo no mesmo projeto",
        "preset_new_default_failed": "O harness não aceitou essa escolha.",
        "preset_new_default_unavailable": "Este harness não mantém um modo padrão para novas sessões.",
        "quota_compact_day": "d",
        "quota_compact_hour": "h",
        "quota_compact_minute": "m",
        "quota_compact_session": "5h",
        "quota_compact_week": "sem",
        "security_entry_title": "Aviso de segurança",
        "security_entry_body": "Este preset exige que você leia e aceite o aviso de segurança antes de usá-lo.",
        "security_entry_confirm": "Entendo e concordo",
        "security_entry_cancel": "Cancelar",
        "security_entry_waiting": "Aguardando o período de leitura…",
    },
    "ru": {
        "subagents_count": "В работе: %1$d из %2$d",
        "subagents_count_no_limit": "В работе: %1$d",
        "subagents_started": "Запущен %1$s",
        "settings_update_no_release": "Релиз ещё не опубликован.",
        "preset_mode_active": "Активный режим",
        "preset_mode_locked": "Harness фиксирует режим после запуска сессии. Запустите новую сессию, чтобы выбрать другой.",
        "preset_new_default_title": "Режим для новых сессий",
        "preset_new_default_hint": "Какой режим использует сессия, запущенная без выбора.",
        "preset_new_default_always": "Всегда режим по умолчанию",
        "preset_new_default_last": "Режим последней сессии",
        "preset_new_default_last_workspace": "Последний режим в том же проекте",
        "preset_new_default_failed": "Harness не принял этот выбор.",
        "preset_new_default_unavailable": "Этот harness не сохраняет режим по умолчанию для новых сессий.",
        "quota_compact_day": "д",
        "quota_compact_hour": "ч",
        "quota_compact_minute": "м",
        "quota_compact_session": "5ч",
        "quota_compact_week": "нед",
        "security_entry_title": "Уведомление безопасности",
        "security_entry_body": "Этот пресет требует прочитать и принять уведомление безопасности перед использованием.",
        "security_entry_confirm": "Я понимаю и согласен",
        "security_entry_cancel": "Отмена",
        "security_entry_waiting": "Ожидание периода чтения…",
    },
    "th": {
        "subagents_count": "กำลังทำงาน: %1$d จาก %2$d",
        "subagents_count_no_limit": "กำลังทำงาน: %1$d",
        "subagents_started": "เริ่ม %1$s",
        "settings_update_no_release": "ยังไม่มีการเผยแพร่รีลีส",
        "preset_mode_active": "โหมดที่ใช้งาน",
        "preset_mode_locked": "ฮาร์เนสจะล็อกโหมดเมื่อเซสชันเริ่มแล้ว เริ่มเซสชันใหม่เพื่อเลือกโหมดอื่น",
        "preset_new_default_title": "โหมดสำหรับเซสชันใหม่",
        "preset_new_default_hint": "โหมดที่เซสชันซึ่งเริ่มโดยไม่เลือกจะใช้ตาม",
        "preset_new_default_always": "ใช้โหมดเริ่มต้นเสมอ",
        "preset_new_default_last": "โหมดของเซสชันล่าสุด",
        "preset_new_default_last_workspace": "โหมดล่าสุดในโปรเจกต์เดียวกัน",
        "preset_new_default_failed": "ฮาร์เนสไม่ยอมรับตัวเลือกนั้น",
        "preset_new_default_unavailable": "ฮาร์เนสนี้ไม่เก็บโหมดเริ่มต้นสำหรับเซสชันใหม่",
        "quota_compact_day": "ว",
        "quota_compact_hour": "ชม",
        "quota_compact_minute": "น",
        "quota_compact_session": "5ชม",
        "quota_compact_week": "สัปดาห์",
        "security_entry_title": "ประกาศความปลอดภัย",
        "security_entry_body": "พรีเซ็ตนี้ต้องอ่านและยอมรับประกาศความปลอดภัยก่อนจึงจะใช้งานได้",
        "security_entry_confirm": "ฉันเข้าใจและยอมรับ",
        "security_entry_cancel": "ยกเลิก",
        "security_entry_waiting": "กำลังรอช่วงเวลาอ่าน…",
    },
    "ur": {
        "subagents_count": "کام کر رہے: %2$d میں سے %1$d",
        "subagents_count_no_limit": "کام کر رہے: %1$d",
        "subagents_started": "%1$s شروع ہوا",
        "settings_update_no_release": "ابھی تک کوئی ریلیز شائع نہیں ہوئی۔",
        "preset_mode_active": "فعال موڈ",
        "preset_mode_locked": "سیشن شروع ہونے کے بعد ہارنیس موڈ مقرر کر دیتا ہے۔ دوسرا موڈ چننے کے لیے نیا سیشن شروع کریں۔",
        "preset_new_default_title": "نئے سیشن کے لیے موڈ",
        "preset_new_default_hint": "موڈ منتخب کیے بغیر شروع کیا گیا سیشن کس موڈ کی پیروی کرے گا۔",
        "preset_new_default_always": "ہمیشہ طے شدہ موڈ",
        "preset_new_default_last": "پچھلے سیشن کا موڈ",
        "preset_new_default_last_workspace": "اسی پروجیکٹ کا پچھلا موڈ",
        "preset_new_default_failed": "ہارنیس نے یہ انتخاب قبول نہیں کیا۔",
        "preset_new_default_unavailable": "یہ ہارنیس نئے سیشن کے لیے طے شدہ موڈ محفوظ نہیں رکھتا۔",
        "quota_compact_day": "دن",
        "quota_compact_hour": "گھ",
        "quota_compact_minute": "من",
        "quota_compact_session": "5گھ",
        "quota_compact_week": "ہفتہ",
        "security_entry_title": "حفاظتی اطلاع",
        "security_entry_body": "اس پریسیٹ کو استعمال کرنے سے پہلے اس کی حفاظتی اطلاع پڑھ کر قبول کرنا ضروری ہے۔",
        "security_entry_confirm": "میں سمجھتا ہوں اور متفق ہوں",
        "security_entry_cancel": "منسوخ کریں",
        "security_entry_waiting": "پڑھنے کی مدت کا انتظار…",
    },
    "zh-rCN": {
        "subagents_count": "运行中：%1$d / %2$d",
        "subagents_count_no_limit": "运行中：%1$d",
        "subagents_started": "已启动 %1$s",
        "settings_update_no_release": "尚未发布任何版本。",
        "preset_mode_active": "当前模式",
        "preset_mode_locked": "会话开始后，harness 会锁定模式。请开始新会话以选择其他模式。",
        "preset_new_default_title": "新会话的模式",
        "preset_new_default_hint": "未选择模式时启动的会话将遵循哪个模式。",
        "preset_new_default_always": "始终使用默认模式",
        "preset_new_default_last": "上一个会话的模式",
        "preset_new_default_last_workspace": "同一项目中的上一个模式",
        "preset_new_default_failed": "harness 未接受该选择。",
        "preset_new_default_unavailable": "此 harness 不为新会话保留默认模式。",
        "quota_compact_day": "天",
        "quota_compact_hour": "时",
        "quota_compact_minute": "分",
        "quota_compact_session": "5时",
        "quota_compact_week": "周",
        "security_entry_title": "安全提示",
        "security_entry_body": "使用此预设前，你需要阅读并接受其安全提示。",
        "security_entry_confirm": "我已理解并同意",
        "security_entry_cancel": "取消",
        "security_entry_waiting": "正在等待阅读时间…",
    },
}

# Locale yang sudah punya 23 kunci ini (tidak disentuh).
SKIP = {"values", "values-in", "values-night"}


def esc(v: str) -> str:
    """Android XML: apostrof tunggal harus di-escape, tag < > & di-escape."""
    v = v.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
    v = re.sub(r"(?<!\\)'", r"\\'", v)
    v = v.replace("\\\\'", "\\'")
    return v


def main() -> int:
    existing = {}
    m = re.search(r"<string name=\"(security_entry_title)\"", (ROOT / "values/strings.xml").read_text(encoding="utf-8"))
    if m:
        print("sumber values/ sudah benar")

    src = (ROOT / "values/strings.xml").read_text(encoding="utf-8")
    # app_name dan sejenisnya bertanda translatable="false" -> tidak wajib diterjemahkan
    order = [
        mm.group(1)
        for mm in re.finditer(r'<string name="([^"]+)"([^>]*)>', src, re.S)
        if 'translatable="false"' not in mm.group(2)
    ]

    total = 0
    for loc, table in T.items():
        p = ROOT / f"values-{loc}/strings.xml"
        if not p.exists():
            print(f"MISSING FILE {p}", file=sys.stderr)
            return 2
        text = p.read_text(encoding="utf-8")
        have = set(re.findall(r'<string name="([^"]+)"', text))
        missing = [k for k in order if k not in have]
        if not missing:
            print(f"{loc}: sudah lengkap")
            continue
        unknown = [k for k in missing if k not in table]
        if unknown:
            print(f"{loc}: tidak ada terjemahan untuk {unknown}", file=sys.stderr)
            return 3
        block = "\n".join(
            f'    <string name="{k}">{esc(table[k])}</string>' for k in missing
        )
        marker = "</resources>"
        if marker not in text:
            print(f"{loc}: tidak ada </resources>", file=sys.stderr)
            return 4
        text = text.replace(marker, block + "\n" + marker)
        p.write_text(text, encoding="utf-8")
        existing[loc] = len(missing)
        total += len(missing)
        print(f"{loc}: +{len(missing)} string")

    print(f"TOTAL ditambahkan: {total}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
