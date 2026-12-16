# Consent and access

> Part of [Android feature specifications](README.md).

- Require [current consent](../../GLOSSARY.md) on first launch and before opening any Fitty feature, including read-only views, Settings, export, and data deletion. Read the current revisions and minimum required revisions of the three documents from the bundled `legal/versions.json`. Require consent again when any saved revision falls below its required revision. An editorial correction that leaves the required revision unchanged keeps existing consent valid.
- Show links to the Russian Terms of Use, Privacy Policy, and training safety guide in the shared offline viewer. Links between bundled documents stay in the viewer. Before acceptance, allow only reading bundled documents, returning to the consent screen, and exiting. Exiting without accepting leaves access blocked on the next launch.
- Start with all three confirmations unchecked. Enable «Принять и продолжить» only when all three are checked.
  - «Мне исполнилось 18 лет.»
  - «Я принимаю пользовательское соглашение и ознакомился с политикой конфиденциальности.»
  - «Я понимаю, что рекомендации приложения носят информационный характер.»
- On «Принять и продолжить», save the current revisions locally before opening Home. The age confirmation has a checkbox only. Keep access blocked if the bundled document data cannot be read or acceptance cannot be saved.
- Apply the same restriction when Android restores an activity, opens a workout from a notification, or sends a timer action. Discard workout links and timer commands received while access is blocked.
- When a Fitty update requires consent, keep training data, including the In-progress workout, logged sets, and saved session and timer state. After acceptance, open Home and make Continue workout available if a workout exists. The [one-time database reset](../architecture.md#distribution-and-migrations) still applies to schemas 1–12 when Room first opens the database. Running timers use the existing deadline and restoration rules.
- Evaluate [«Что нового»](../app-updates.md#whats-new-after-an-update) after consent. Keep it pending while an In-progress workout exists.
