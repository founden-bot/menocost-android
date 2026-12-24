"""Writes store/listing.json, everything Google Play's console asks about the app: make_listing.py   (the words live here)
   Name and first lines use what women type there, from Google Play's own completions (24 Dec 2026): "menopause tracker",
   "perimenopause tracker", "hrt tracker", "hrt patch reminder", "hot flash tracker". ranks.py reads where that puts us."""
import json, pathlib
FULL = """A menopause and perimenopause tracker for women on HRT: keep your estrogen patch days, pills and gels on schedule, see how your symptoms change, and know what a refill costs today.

HRT PATCH REMINDER
• Reminders for an estrogen patch changed once or twice a week, a pill every night, a gel, a cream, an insert or a ring
• The next spot to use, so each one rests for at least a week
• A patch you missed stays on the list until you change it
• Reminders that never name a medicine, if you prefer

REFILLS
• Counts what is left in the box and warns you about a week before you run out
• Today's cash price and stock at Mark Cuban Cost Plus Drugs for your medicine and strength
• What you pay now, set beside it for the same number of days

MENOPAUSE SYMPTOM TRACKER
• A hot flash tracker by mild, moderate and severe, with night sweats, sleep, mood, joints, bleeding and more
• Charts for 30 days, 90 days or a year, with a line on the day a medicine started
• A report for your visit: 90 days on paper or as a PDF

PRIVATE
• No account and no ads
• What you log stays on your phone and in your own encrypted Google backup. MenoCost never receives it
• Lock the app with your phone's screen lock, save a copy, or delete everything

THE MEDICINES IT KNOWS
FDA-approved hormone replacement therapy (HRT) sold in the US: estradiol patches, gels, spray, tablets and rings, progesterone, tablets that hold two hormones, and vaginal estrogen. Also the FDA-approved hot flash prescriptions without hormones. You can type in a medicine of your own, for perimenopause, menopause or anything else.

PLEASE READ
This app is not a medical device and does not diagnose, treat, cure or prevent any medical condition. It keeps your records and compares prices, and it never tells you what dose to take. Ask your doctor or another healthcare professional before you start, stop or change a medicine. The sources of its medical facts are listed under More.

Nothing is sold in the app, and every prescription medicine in it needs a prescription from a licensed clinician. MenoCost.com is an independent price comparison, not a clinic or a pharmacy. For people in the United States, 18 and older."""
NOTES = """No account or sign-in is needed.

To see it work: tap "Add my first medicine", choose Vivelle-Dot, choose a strength (for example 0.05 mg), turn on "Count what I have left" and tap Save. The Today tab then shows the patch and the next spot. The Refills tab shows today's cash price for that strength.

What it does not do: it sells no medicine, takes no order, handles no prescription and gives no diagnosis, dose or treatment advice. Compounded and unapproved products are not in it.

Medical information: More > Sources names the source of every medical fact in the app (FDA labels, FDA guidance, the Office on Women's Health and the National Institute on Aging).

Privacy: everything the person logs stays in one file on the phone. The app's only network request downloads a public price list, the same for everybody, from https://menocost.com/api/v1/refills. It sends nothing about the person.

"Compare all prices" opens menocost.com, our own price comparison site, in the person's browser. The website menocost.com and this app belong to the same company, O-mega Enterprise, Inc."""
LISTING = {
    "package": "com.menocost.app",
    "title": "Menopause & HRT Patch Tracker",
    "shortDescription": "Perimenopause and hot flash tracker, HRT patch reminder, today's refill price",
    "fullDescription": FULL,
    "language": "en-US",
    "category": "Health & Fitness",
    "tags": "Medication reminder, symptom tracker, women's health (the nearest the console offers)",
    "type": "App, free, no in-app purchases",
    "countries": ["United States"],
    "website": "https://menocost.com/hrt-patch-tracker-app",
    "email": "hello@menocost.com",
    "phone": "+1 302 621 2680",
    "privacyPolicy": "https://menocost.com/legal/privacy",
    "appAccess": "All functionality is available without special access. No account or sign-in.",
    "ads": "No, the app contains no ads.",
    "targetAudience": "18 and over only. Not appealing to children.",
    "news": "No.",
    "government": "No.",
    "financialFeatures": "None.",
    "advertisingId": "No, the app does not use an advertising ID.",
    "dataSafety": {
        "collectsOrShares": "No user data is collected or shared.",
        "why": "No account, no analytics or advertising library, no identifiers sent. Medicines, symptoms and notes stay in one file on the phone; Android puts that file into the person's own Google backup only where the backup is encrypted with the screen lock (clientSideEncryption). A copy or a report leaves the phone only when the person shares it from the system's own sheet. The only request the app makes is a read of the public price list https://menocost.com/api/v1/refills over HTTPS, which carries nothing about the person.",
    },
    "healthApps": {
        "features": "Medication and treatment management (reminders the person sets, a count of what is left, prices of prescription medicines), and reproductive and sexual health (a menopause symptom log). Not a medical device, no health data collected by us, no Health Connect permissions, no human-subjects research.",
        "why": "The app reminds, records and compares prices. It diagnoses nothing, suggests no medicine or dose, sells nothing and takes no order.",
    },
    "contentRating": {
        "category": "All other app types (reference and utility)",
        "answers": "No violence, no sexual content or nudity, no profanity, no gambling, no user-generated content shown to others, no user interaction, no location sharing, no digital purchases. It names prescription medicines and their prices (legal medicines, no encouragement of use, no illegal drugs, alcohol or tobacco).",
    },
    "permissions": "POST_NOTIFICATIONS (asked when the first reminder is saved), RECEIVE_BOOT_COMPLETED (sets the next reminder again after a restart), INTERNET (the price list). No exact-alarm permission.",
    "reviewNotes": NOTES,
}
assert len(LISTING["title"]) <= 30 and len(LISTING["shortDescription"]) <= 80 and len(FULL) <= 4000, (len(LISTING["title"]), len(LISTING["shortDescription"]), len(FULL))
text = json.dumps(LISTING, ensure_ascii=False, indent=2)
assert chr(0x2014) not in text
(pathlib.Path(__file__).parent / "listing.json").write_text(text + "\n")
print(len(LISTING["title"]), len(LISTING["shortDescription"]), len(FULL))
