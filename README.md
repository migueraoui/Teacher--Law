# التشريع المدرسي

Searchable reference for Algerian teachers. Every article of three official texts, with filters by corps and topic:

| Text | Articles | Languages |
| --- | --- | --- |
| Décret exécutif 25-54, statut particulier (JO n° 04, 23 January 2025) | 293 | Arabic, French |
| Décret exécutif 25-55, régime indemnitaire (JO n° 04, 23 January 2025) | 17 | Arabic, French |
| Loi 08-04, loi d'orientation sur l'éducation nationale (JO n° 04, 27 January 2008) | 106 | Arabic |

This is not an official site. The texts are shown as published in those two issues, without later amendments. The reference is the Journal officiel: https://www.joradp.dz

## Run it

There is no build step. Open `index.html`, or serve the folder:

    python3 -m http.server

## Publish on GitHub Pages

Settings > Pages > Source: Deploy from a branch > `main`, folder `/ (root)`.

## Files

| Path | Contents |
| --- | --- |
| `index.html` | Page structure |
| `assets/app.js` | Search, filters, routing, reader |
| `assets/style.css` | Layout and colours (tokens at the top) |
| `assets/laws.js` | The texts, one article per line, plus corps, topics and the grade table |
| `pdf/` | The two original Journal officiel issues (`jo-*.pdf`) and one file per text and language for the download tab |
| `sw.js` | Offline support. Raise the version in `CACHE` if you rename files |

## Edit or add an article

In `assets/laws.js` each article is one line: `d` text id, `n` number, `h`/`s` headings, `c` corps (`[]` = all staff, `null` = not about staff), `t` topics, `ar`/`fr` paragraphs.

Font: Vazirmatn, SIL Open Font License (`assets/fonts/OFL.txt`).
