# Bloodlines (Paper 1.21.4+, Java 21)

Bauen:   mvn package        ->  target/Bloodlines.jar
Nutzen:  Jar in den plugins-Ordner des Paper-Servers legen, Server starten.
Config:  plugins/Bloodlines/config.yml  (danach /bloodlines reload)

Befehle
  /family [info|list|me|rename <name>|color <farbe>]
  /marriage <spieler> | accept | deny | divorce | info
  /consort  <spieler> | accept | deny | remove <spieler> | list
  /child    <spieler> | accept | deny     (nur mit Ehepartner/Konkubine)
  /age                                    (Lebensstufe)
  /fc [nachricht]                         (Familienchat, ohne Text = Toggle)
  /bloodlines reload|save|info|setstage|revive|setfamily   (bloodlines.admin)
Permission bloodlines.bypass: kein Tod-Bann (z.B. fuer Admins).
