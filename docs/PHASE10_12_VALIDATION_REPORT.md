# Validation des phases 10–12 : Telegram et crédit

## Validation E2E réelle

La campagne manuelle a réussi après rétablissement de TLS. Un CLIENT a associé son compte Telegram, annulé un brouillon sans création, puis confirmé une demande de **1 000 MAD sur 4 mois**. Telegram a retourné la référence. La demande est apparue dans Angular pour ADVISOR, a été acceptée, puis le CLIENT a vu le statut **ACCEPTED**.

## Tests automatisés

Résultat ciblé rapporté : **77 PASS, 0 FAIL, 1 ignoré**. Le test ignoré reste explicitement non validé. Cette preuve automatisée est distincte du parcours E2E manuel réel décrit ci-dessus.

## Portée

Le parcours validé couvre l'association CLIENT, l'annulation, la création Telegram, la visibilité ADVISOR, l'acceptation et la consultation CLIENT. TLS était rétabli pendant le test réussi.
