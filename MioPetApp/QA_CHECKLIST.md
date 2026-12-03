# MioPet QA checklist

Tick each line on a real phone (or emulator) before the demo. "Expect" says what should happen.

## Start and login
- [ ] Open app: animated splash, then animated login screen. Expect: no crash, paw animation, form slides in.
- [ ] Register with name, email, password (6+ chars). Expect: welcome check-mark animation, then Home.
- [ ] Wrong password. Expect: "Email or password is not correct."
- [ ] Forgot password with a real email. Expect: confirmation message, reset email arrives.
- [ ] Close and reopen the app. Expect: no login screen, no welcome animation, straight to Home.
- [ ] Profile -> Log out. Expect: back to login.

## Pets (add, edit, delete)
- [ ] Add a dog with name, breed, birth year, weight. Expect: appears on Pets tab and Home.
- [ ] Add a cat. Expect: pet switcher on Home shows both.
- [ ] Pick a photo on the pet form. Expect: avatar shows it everywhere.
- [ ] Empty name, birth year 1900, weight 500. Expect: red messages, nothing saved.
- [ ] Pets -> pet -> Edit Profile -> change name -> Save. Expect: updated everywhere.
- [ ] Edit Profile -> Delete pet -> confirm. Expect: pet and its records gone, back on Pets list. Cancel keeps it.

## Records (add, edit, delete)
- [ ] + -> Activity: Walk 30 min. Expect: saved, in Recent Records and on Home.
- [ ] Feeding (meal + grams), Water (ml), Health (weight, appetite 1-5, energy), Behaviour, Medication, Note. Expect: each saves.
- [ ] Save with nothing filled. Expect: clear error messages.
- [ ] Time set in the future. Expect: "This time is in the future".
- [ ] Add the same feeding twice within 2 hours. Expect: "Possible double entry" dialog, Save anyway works (rule D-01).
- [ ] Tap a record -> change a value -> Save changes. Expect: list updates.
- [ ] Tap a record -> Delete record -> confirm. Expect: removed, insights recalculate.
- [ ] Add a context tag (e.g. Visitors). Expect: shown on the record row.

## Voice quick-log
- [ ] + -> mic -> say "Milo ate 200 grams". Expect: confirm dialog, then Feeding form pre-filled with 200 g.
- [ ] Type "walked 30 minutes" in the text box -> Understand this. Expect: Activity draft.
- [ ] Say something unrelated. Expect: "Sorry, I could not understand that".
- [ ] Say "Luna scratching" with two pets. Expect: Luna becomes the selected pet.

## Insights and alerts
- [ ] Settings -> Load demo data. Expect: Milo and Luna appear with "Demo" label.
- [ ] Home / Insights show alerts (B-01, R-01, R-02, P-01, F-01, D-01 for Milo; R-03 for Luna). Expect: each has title, message, confidence.
- [ ] Open an alert -> "Why am I seeing this?" Expect: baseline, recent value, deviation %, rule ID.
- [ ] Dismiss / snooze an alert. Expect: hidden; Restore hidden alerts brings it back.
- [ ] Patterns screen. Expect: "Scratching often logged after Visitors"-style pattern for the demo dog.
- [ ] New pet with no data. Expect: "Still learning" (L-01), no alerts.

## Reminders and Care Circle
- [ ] Profile -> Reminders -> Add (daily 2 minutes from now). Expect: notification arrives at that time.
- [ ] Weekly reminder with no day chosen. Expect: "Choose at least one day".
- [ ] Edit and delete a reminder. Expect: updates / disappears and stops notifying.
- [ ] Toggle the switch off. Expect: "Turned off", no notification.
- [ ] Tap "Already done". Expect: shows "Done by <name> today"; Undo works; R-03 for that medication clears.
- [ ] Care Circle: invite a second registered email as Editor. Expect: appears in member list.
- [ ] On phone 2: pet appears; Editor can add records; Viewer sees the view-only banner and cannot add/edit/delete.
- [ ] Owner changes a role / removes a member. Expect: takes effect on phone 2.
- [ ] Invite an email that is not registered. Expect: "No MioPet account uses that email."

## Reports, food, emergency
- [ ] Profile -> Reports: switch 7 / 14 / 30 days and chart metric. Expect: numbers and bars change.
- [ ] Export PDF and share. Expect: PDF opens with pet name, period, summary, changes, timeline, medications, disclaimer.
- [ ] Food Stock: bag 3 kg, 100 g x 2 meals. Expect: "About N days left" and basis line.
- [ ] Set days left below 7 / 3 (demo dog). Expect: yellow/red card and a notification.
- [ ] Clear food stock. Expect: back to "No estimate yet".
- [ ] Emergency Card with vet phone. Expect: QR code, Call vet opens dialer, Share as text works.

## Assistant and Contact Us
- [ ] "When did Milo last eat?" Expect: answer from your records.
- [ ] "Can my dog eat grapes?" Expect: safety answer with source, review date, rule S-01.
- [ ] "My dog had a seizure". Expect: urgent message, rule K-01.
- [ ] Chips Appetite Tips / Normal Behaviour? / Health Advice. Expect: replies; Health Advice never diagnoses.
- [ ] Unknown question. Expect: "I can't answer that" with Contact Us link.
- [ ] Clear chat. Expect: history removed.
- [ ] Contact Us: send a message. Expect: appears under "Your messages" with status Sent. FAQ items expand.

## Settings and data
- [ ] Change name -> Save. Expect: Home greeting updates.
- [ ] Export records (CSV). Expect: share sheet, file opens in Sheets/Excel.
- [ ] Remove demo data. Expect: demo pets gone, your own pets untouched.
- [ ] How MioPet decides. Expect: all rules with thresholds, safety sources.
- [ ] Delete my account -> confirm. Expect: returns to login; logging in again fails. (If it asks to log in again first, do that and retry.)

## Layout and robustness
- [ ] Rotate the phone on Home, a form and Assistant. Expect: no crash.
- [ ] Turn on airplane mode, add a record, turn it off. Expect: record syncs later.
- [ ] Large system font size. Expect: text readable, no overlap on the main screens.
- [ ] Keyboard open in forms. Expect: focused field stays visible; bottom bar hides while typing.
