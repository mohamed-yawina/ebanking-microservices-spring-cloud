# Tests de sécurité réels Ebank et OpenFeign

---

## Mission 4.9.7 — Ebank / OpenFeign

Exécution UTC : 2026-12-22T16:24:01.353Z

**INCOMPLÈTE — PASS 367 · FAIL 0 · BLOCKED 1**

Les tests dépendant d’un token absent sont BLOCKED. Un échec de connexion ou de validation obligatoire est FAIL.

| Périmètre | Test | Résultat | Détail |
|---|---|---|---|
| Git | Branche feature/ebanking-v2 | PASS |  |
| Docker | Keycloak et sa base sains | PASS |  |
| Public | Discovery HTTP 200 | PASS |  |
| Public | Discovery issuer and local endpoints | PASS |  |
| Public | Authorization Code and PKCE S256 advertised | PASS |  |
| Public | JWKS HTTP 200 | PASS |  |
| Public | RSA signing key for RS256 | PASS |  |
| Public | Missing token HTTP 401 | PASS |  |
| Public | Invalid token HTTP 401 | PASS |  |
| Associations | Configuration Customer déployée disponible | PASS |  |
| Exécution | Marqueur fictif de la campagne | PASS | e2e497-6cf65f80-40ae-470b-9dc8-af0bad41a793 |
| Gateway | GET /actuator/health | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / anonyme | GET /accounts | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Gateway / anonyme | GET /accounts (JWT invalide) | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Gateway / anonyme | GET /accounts/227e5f5d-8796-43be-bea2-09b737e665a1 | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Gateway / anonyme | GET /accounts/227e5f5d-8796-43be-bea2-09b737e665a1 (JWT invalide) | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Gateway / anonyme | GET /accounts/227e5f5d-8796-43be-bea2-09b737e665a1/details | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Gateway / anonyme | GET /accounts/227e5f5d-8796-43be-bea2-09b737e665a1/details (JWT invalide) | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Gateway / anonyme | GET /accounts/customer/9223372036854775807 | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Gateway / anonyme | GET /accounts/customer/9223372036854775807 (JWT invalide) | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Gateway / anonyme | GET /accounts/<inexistant> (headers falsifiés) | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Ebank direct | GET /actuator/health | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / anonyme | GET /accounts | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Ebank direct / anonyme | GET /accounts (JWT invalide) | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Ebank direct / anonyme | GET /accounts/227e5f5d-8796-43be-bea2-09b737e665a1 | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Ebank direct / anonyme | GET /accounts/227e5f5d-8796-43be-bea2-09b737e665a1 (JWT invalide) | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Ebank direct / anonyme | GET /accounts/227e5f5d-8796-43be-bea2-09b737e665a1/details | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Ebank direct / anonyme | GET /accounts/227e5f5d-8796-43be-bea2-09b737e665a1/details (JWT invalide) | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Ebank direct / anonyme | GET /accounts/customer/9223372036854775807 | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Ebank direct / anonyme | GET /accounts/customer/9223372036854775807 (JWT invalide) | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Ebank direct / anonyme | GET /accounts/<inexistant> (headers falsifiés) | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| advisor1 | Capture OAuth et state | PASS | Location HTTP |
| advisor1 | Échange du code PKCE | PASS |  |
| advisor1 | Signature JWT RS256 via JWKS | PASS |  |
| advisor1 | Issuer exact | PASS |  |
| advisor1 | Audience ebanking-api | PASS |  |
| advisor1 | exp obligatoire, iat et durée 300 s | PASS |  |
| advisor1 | nbf facultatif et valide | PASS |  |
| advisor1 | sub non vide et compte attendu | PASS |  |
| advisor1 | Rôle realm attendu | PASS |  |
| advisor1 | UserInfo HTTP 200 | PASS | HTTP 200 |
| advisor1 | UserInfo sub cohérent | PASS |  |
| Inventaire | GET /accounts | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Inventaire | GET /customers | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / advisor1 | GET /accounts | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / advisor1 | GET /accounts/customer/1 | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / advisor1 | GET /accounts/customer/2 | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / advisor1 | GET /accounts/customer/3 | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / advisor1 | GET /accounts/a44ff137-f22a-4461-8c61-4e5c5749899d | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / advisor1 | GET /accounts/a44ff137-f22a-4461-8c61-4e5c5749899d/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / advisor1 | GET /accounts/60fdd774-5c4a-4e14-88fa-6f01fb5c9b78 | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / advisor1 | GET /accounts/60fdd774-5c4a-4e14-88fa-6f01fb5c9b78/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / advisor1 | GET /accounts/ef63bf31-50c8-4c18-ae6f-d82595e3f65b | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / advisor1 | GET /accounts/ef63bf31-50c8-4c18-ae6f-d82595e3f65b/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / advisor1 | GET /accounts/202eb04f-18d9-4509-a3e9-ee81eb39be9d | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / advisor1 | GET /accounts/202eb04f-18d9-4509-a3e9-ee81eb39be9d/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / advisor1 | GET /accounts/2709b37e-7abb-49ac-b177-fe06c200c651 | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / advisor1 | GET /accounts/2709b37e-7abb-49ac-b177-fe06c200c651/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / advisor1 | GET /accounts/84dec452-555c-4d78-8ecc-9a1e1c80299c | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / advisor1 | GET /accounts/84dec452-555c-4d78-8ecc-9a1e1c80299c/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / advisor1 | GET /accounts/6892ac34-f4cc-4bee-9fcf-9943eb9dace8 | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / advisor1 | GET /accounts/6892ac34-f4cc-4bee-9fcf-9943eb9dace8/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / advisor1 | GET /accounts/d7063c12-b660-4c0b-9037-0a70bc1f6e65 | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / advisor1 | GET /accounts/d7063c12-b660-4c0b-9037-0a70bc1f6e65/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / advisor1 | GET /accounts/f4fffc8b-d632-4a78-ad20-a1b3f2d73da4 | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / advisor1 | GET /accounts/f4fffc8b-d632-4a78-ad20-a1b3f2d73da4/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / advisor1 | GET /accounts/0b16a053-2b1d-4f58-8fe2-a8b292060248 | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / advisor1 | GET /accounts/0b16a053-2b1d-4f58-8fe2-a8b292060248/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / advisor1 | GET /accounts/bdd6688d-8c11-4fef-a760-54cd474ab956 | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / advisor1 | GET /accounts/bdd6688d-8c11-4fef-a760-54cd474ab956/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / advisor1 | GET /accounts/3e8f658f-7bc6-4a2f-8d4e-212f45b2a7a5 | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / advisor1 | GET /accounts/3e8f658f-7bc6-4a2f-8d4e-212f45b2a7a5/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / advisor1 | GET /accounts/241602b5-7686-404e-8056-02de36bf4a92 | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / advisor1 | GET /accounts/241602b5-7686-404e-8056-02de36bf4a92/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / advisor1 | GET /accounts/de618c66-1871-426d-a2b1-bb2f902eb6fe | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / advisor1 | GET /accounts/de618c66-1871-426d-a2b1-bb2f902eb6fe/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / advisor1 | GET /accounts/29d89c72-3d32-4fb9-8e3b-1b2d581bcf95 | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / advisor1 | GET /accounts/29d89c72-3d32-4fb9-8e3b-1b2d581bcf95/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / advisor1 | GET /accounts/227e5f5d-8796-43be-bea2-09b737e665a1 | PASS | Attendu HTTP 404 ; observé HTTP 404 |
| Gateway / advisor1 | GET /accounts/not/declared/path | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / advisor1 | GET /accounts | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / advisor1 | GET /accounts/customer/1 | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / advisor1 | GET /accounts/customer/2 | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / advisor1 | GET /accounts/customer/3 | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / advisor1 | GET /accounts/a44ff137-f22a-4461-8c61-4e5c5749899d | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / advisor1 | GET /accounts/a44ff137-f22a-4461-8c61-4e5c5749899d/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / advisor1 | GET /accounts/60fdd774-5c4a-4e14-88fa-6f01fb5c9b78 | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / advisor1 | GET /accounts/60fdd774-5c4a-4e14-88fa-6f01fb5c9b78/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / advisor1 | GET /accounts/ef63bf31-50c8-4c18-ae6f-d82595e3f65b | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / advisor1 | GET /accounts/ef63bf31-50c8-4c18-ae6f-d82595e3f65b/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / advisor1 | GET /accounts/202eb04f-18d9-4509-a3e9-ee81eb39be9d | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / advisor1 | GET /accounts/202eb04f-18d9-4509-a3e9-ee81eb39be9d/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / advisor1 | GET /accounts/2709b37e-7abb-49ac-b177-fe06c200c651 | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / advisor1 | GET /accounts/2709b37e-7abb-49ac-b177-fe06c200c651/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / advisor1 | GET /accounts/84dec452-555c-4d78-8ecc-9a1e1c80299c | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / advisor1 | GET /accounts/84dec452-555c-4d78-8ecc-9a1e1c80299c/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / advisor1 | GET /accounts/6892ac34-f4cc-4bee-9fcf-9943eb9dace8 | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / advisor1 | GET /accounts/6892ac34-f4cc-4bee-9fcf-9943eb9dace8/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / advisor1 | GET /accounts/d7063c12-b660-4c0b-9037-0a70bc1f6e65 | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / advisor1 | GET /accounts/d7063c12-b660-4c0b-9037-0a70bc1f6e65/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / advisor1 | GET /accounts/f4fffc8b-d632-4a78-ad20-a1b3f2d73da4 | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / advisor1 | GET /accounts/f4fffc8b-d632-4a78-ad20-a1b3f2d73da4/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / advisor1 | GET /accounts/0b16a053-2b1d-4f58-8fe2-a8b292060248 | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / advisor1 | GET /accounts/0b16a053-2b1d-4f58-8fe2-a8b292060248/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / advisor1 | GET /accounts/bdd6688d-8c11-4fef-a760-54cd474ab956 | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / advisor1 | GET /accounts/bdd6688d-8c11-4fef-a760-54cd474ab956/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / advisor1 | GET /accounts/3e8f658f-7bc6-4a2f-8d4e-212f45b2a7a5 | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / advisor1 | GET /accounts/3e8f658f-7bc6-4a2f-8d4e-212f45b2a7a5/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / advisor1 | GET /accounts/241602b5-7686-404e-8056-02de36bf4a92 | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / advisor1 | GET /accounts/241602b5-7686-404e-8056-02de36bf4a92/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / advisor1 | GET /accounts/de618c66-1871-426d-a2b1-bb2f902eb6fe | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / advisor1 | GET /accounts/de618c66-1871-426d-a2b1-bb2f902eb6fe/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / advisor1 | GET /accounts/29d89c72-3d32-4fb9-8e3b-1b2d581bcf95 | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / advisor1 | GET /accounts/29d89c72-3d32-4fb9-8e3b-1b2d581bcf95/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / advisor1 | GET /accounts/227e5f5d-8796-43be-bea2-09b737e665a1 | PASS | Attendu HTTP 404 ; observé HTTP 404 |
| Ebank direct / advisor1 | GET /accounts/not/declared/path | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / advisor1 | POST /accounts (temporaire) | PASS | Attendu HTTP 201 ; observé HTTP 201 |
| Gateway / advisor1 | PUT /accounts/<temp> | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / anonyme | POST /accounts (JWT absent) | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Gateway / anonyme | PUT /accounts/<temp> (JWT absent) | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Gateway / anonyme | DELETE /accounts/<temp> (JWT absent) | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Gateway / anonyme | POST /accounts (JWT invalide) | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Gateway / anonyme | PUT /accounts/<temp> (JWT invalide) | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Gateway / anonyme | DELETE /accounts/<temp> (JWT invalide) | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Ebank direct / advisor1 | POST /accounts (temporaire) | PASS | Attendu HTTP 201 ; observé HTTP 201 |
| Ebank direct / advisor1 | PUT /accounts/<temp> | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / anonyme | POST /accounts (JWT absent) | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Ebank direct / anonyme | PUT /accounts/<temp> (JWT absent) | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Ebank direct / anonyme | DELETE /accounts/<temp> (JWT absent) | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Ebank direct / anonyme | POST /accounts (JWT invalide) | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Ebank direct / anonyme | PUT /accounts/<temp> (JWT invalide) | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Ebank direct / anonyme | DELETE /accounts/<temp> (JWT invalide) | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| client1 | Capture OAuth et state | PASS | Location HTTP |
| client1 | Échange du code PKCE | PASS |  |
| client1 | Signature JWT RS256 via JWKS | PASS |  |
| client1 | Issuer exact | PASS |  |
| client1 | Audience ebanking-api | PASS |  |
| client1 | exp obligatoire, iat et durée 300 s | PASS |  |
| client1 | nbf facultatif et valide | PASS |  |
| client1 | sub non vide et compte attendu | PASS |  |
| client1 | Rôle realm attendu | PASS |  |
| client1 | Association sub effective Customer | PASS | Association confirmée (sub masqué) |
| client1 | UserInfo HTTP 200 | PASS | HTTP 200 |
| client1 | UserInfo sub cohérent | PASS |  |
| Gateway / client1 | GET /accounts | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client1 | GET /accounts/customer/1 | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / client1 | GET /accounts/customer/2 | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client1 | GET /accounts/customer/3 | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client1 | GET /accounts/a44ff137-f22a-4461-8c61-4e5c5749899d | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / client1 | GET /accounts/a44ff137-f22a-4461-8c61-4e5c5749899d/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / client1 | GET /accounts/60fdd774-5c4a-4e14-88fa-6f01fb5c9b78 | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client1 | GET /accounts/60fdd774-5c4a-4e14-88fa-6f01fb5c9b78/details | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client1 | GET /accounts/ef63bf31-50c8-4c18-ae6f-d82595e3f65b | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client1 | GET /accounts/ef63bf31-50c8-4c18-ae6f-d82595e3f65b/details | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client1 | GET /accounts/202eb04f-18d9-4509-a3e9-ee81eb39be9d | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / client1 | GET /accounts/202eb04f-18d9-4509-a3e9-ee81eb39be9d/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / client1 | GET /accounts/2709b37e-7abb-49ac-b177-fe06c200c651 | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client1 | GET /accounts/2709b37e-7abb-49ac-b177-fe06c200c651/details | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client1 | GET /accounts/84dec452-555c-4d78-8ecc-9a1e1c80299c | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client1 | GET /accounts/84dec452-555c-4d78-8ecc-9a1e1c80299c/details | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client1 | GET /accounts/6892ac34-f4cc-4bee-9fcf-9943eb9dace8 | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / client1 | GET /accounts/6892ac34-f4cc-4bee-9fcf-9943eb9dace8/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / client1 | GET /accounts/d7063c12-b660-4c0b-9037-0a70bc1f6e65 | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client1 | GET /accounts/d7063c12-b660-4c0b-9037-0a70bc1f6e65/details | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client1 | GET /accounts/f4fffc8b-d632-4a78-ad20-a1b3f2d73da4 | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client1 | GET /accounts/f4fffc8b-d632-4a78-ad20-a1b3f2d73da4/details | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client1 | GET /accounts/0b16a053-2b1d-4f58-8fe2-a8b292060248 | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / client1 | GET /accounts/0b16a053-2b1d-4f58-8fe2-a8b292060248/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / client1 | GET /accounts/bdd6688d-8c11-4fef-a760-54cd474ab956 | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client1 | GET /accounts/bdd6688d-8c11-4fef-a760-54cd474ab956/details | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client1 | GET /accounts/3e8f658f-7bc6-4a2f-8d4e-212f45b2a7a5 | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client1 | GET /accounts/3e8f658f-7bc6-4a2f-8d4e-212f45b2a7a5/details | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client1 | GET /accounts/241602b5-7686-404e-8056-02de36bf4a92 | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / client1 | GET /accounts/241602b5-7686-404e-8056-02de36bf4a92/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / client1 | GET /accounts/de618c66-1871-426d-a2b1-bb2f902eb6fe | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client1 | GET /accounts/de618c66-1871-426d-a2b1-bb2f902eb6fe/details | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client1 | GET /accounts/29d89c72-3d32-4fb9-8e3b-1b2d581bcf95 | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client1 | GET /accounts/29d89c72-3d32-4fb9-8e3b-1b2d581bcf95/details | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client1 | GET /accounts/60fdd774-5c4a-4e14-88fa-6f01fb5c9b78 (headers falsifiés) | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client1 | GET /accounts/60fdd774-5c4a-4e14-88fa-6f01fb5c9b78/details (headers falsifiés) | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client1 | GET /accounts/customer/2 (headers falsifiés) | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client1 | GET /accounts/227e5f5d-8796-43be-bea2-09b737e665a1 | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client1 | GET /accounts/227e5f5d-8796-43be-bea2-09b737e665a1/details | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client1 | GET /accounts | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client1 | GET /accounts/customer/1 | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / client1 | GET /accounts/customer/2 | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client1 | GET /accounts/customer/3 | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client1 | GET /accounts/a44ff137-f22a-4461-8c61-4e5c5749899d | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / client1 | GET /accounts/a44ff137-f22a-4461-8c61-4e5c5749899d/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / client1 | GET /accounts/60fdd774-5c4a-4e14-88fa-6f01fb5c9b78 | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client1 | GET /accounts/60fdd774-5c4a-4e14-88fa-6f01fb5c9b78/details | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client1 | GET /accounts/ef63bf31-50c8-4c18-ae6f-d82595e3f65b | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client1 | GET /accounts/ef63bf31-50c8-4c18-ae6f-d82595e3f65b/details | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client1 | GET /accounts/202eb04f-18d9-4509-a3e9-ee81eb39be9d | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / client1 | GET /accounts/202eb04f-18d9-4509-a3e9-ee81eb39be9d/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / client1 | GET /accounts/2709b37e-7abb-49ac-b177-fe06c200c651 | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client1 | GET /accounts/2709b37e-7abb-49ac-b177-fe06c200c651/details | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client1 | GET /accounts/84dec452-555c-4d78-8ecc-9a1e1c80299c | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client1 | GET /accounts/84dec452-555c-4d78-8ecc-9a1e1c80299c/details | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client1 | GET /accounts/6892ac34-f4cc-4bee-9fcf-9943eb9dace8 | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / client1 | GET /accounts/6892ac34-f4cc-4bee-9fcf-9943eb9dace8/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / client1 | GET /accounts/d7063c12-b660-4c0b-9037-0a70bc1f6e65 | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client1 | GET /accounts/d7063c12-b660-4c0b-9037-0a70bc1f6e65/details | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client1 | GET /accounts/f4fffc8b-d632-4a78-ad20-a1b3f2d73da4 | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client1 | GET /accounts/f4fffc8b-d632-4a78-ad20-a1b3f2d73da4/details | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client1 | GET /accounts/0b16a053-2b1d-4f58-8fe2-a8b292060248 | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / client1 | GET /accounts/0b16a053-2b1d-4f58-8fe2-a8b292060248/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / client1 | GET /accounts/bdd6688d-8c11-4fef-a760-54cd474ab956 | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client1 | GET /accounts/bdd6688d-8c11-4fef-a760-54cd474ab956/details | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client1 | GET /accounts/3e8f658f-7bc6-4a2f-8d4e-212f45b2a7a5 | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client1 | GET /accounts/3e8f658f-7bc6-4a2f-8d4e-212f45b2a7a5/details | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client1 | GET /accounts/241602b5-7686-404e-8056-02de36bf4a92 | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / client1 | GET /accounts/241602b5-7686-404e-8056-02de36bf4a92/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / client1 | GET /accounts/de618c66-1871-426d-a2b1-bb2f902eb6fe | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client1 | GET /accounts/de618c66-1871-426d-a2b1-bb2f902eb6fe/details | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client1 | GET /accounts/29d89c72-3d32-4fb9-8e3b-1b2d581bcf95 | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client1 | GET /accounts/29d89c72-3d32-4fb9-8e3b-1b2d581bcf95/details | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client1 | GET /accounts/60fdd774-5c4a-4e14-88fa-6f01fb5c9b78 (headers falsifiés) | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client1 | GET /accounts/60fdd774-5c4a-4e14-88fa-6f01fb5c9b78/details (headers falsifiés) | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client1 | GET /accounts/customer/2 (headers falsifiés) | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client1 | GET /accounts/227e5f5d-8796-43be-bea2-09b737e665a1 | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client1 | GET /accounts/227e5f5d-8796-43be-bea2-09b737e665a1/details | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client1 | POST /accounts (temporaire) | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client1 | PUT /accounts/<temp> | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client1 | DELETE /accounts/<temp> | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client1 | POST /accounts (temporaire) | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client1 | PUT /accounts/<temp> | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client1 | DELETE /accounts/<temp> | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| client2 | Capture OAuth et state | PASS | Location HTTP |
| client2 | Échange du code PKCE | PASS |  |
| client2 | Signature JWT RS256 via JWKS | PASS |  |
| client2 | Issuer exact | PASS |  |
| client2 | Audience ebanking-api | PASS |  |
| client2 | exp obligatoire, iat et durée 300 s | PASS |  |
| client2 | nbf facultatif et valide | PASS |  |
| client2 | sub non vide et compte attendu | PASS |  |
| client2 | Rôle realm attendu | PASS |  |
| client2 | Association sub effective Customer | PASS | Association confirmée (sub masqué) |
| client2 | UserInfo HTTP 200 | PASS | HTTP 200 |
| client2 | UserInfo sub cohérent | PASS |  |
| Gateway / client2 | GET /accounts | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client2 | GET /accounts/customer/1 | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client2 | GET /accounts/customer/2 | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / client2 | GET /accounts/customer/3 | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client2 | GET /accounts/a44ff137-f22a-4461-8c61-4e5c5749899d | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client2 | GET /accounts/a44ff137-f22a-4461-8c61-4e5c5749899d/details | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client2 | GET /accounts/60fdd774-5c4a-4e14-88fa-6f01fb5c9b78 | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / client2 | GET /accounts/60fdd774-5c4a-4e14-88fa-6f01fb5c9b78/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / client2 | GET /accounts/ef63bf31-50c8-4c18-ae6f-d82595e3f65b | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client2 | GET /accounts/ef63bf31-50c8-4c18-ae6f-d82595e3f65b/details | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client2 | GET /accounts/202eb04f-18d9-4509-a3e9-ee81eb39be9d | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client2 | GET /accounts/202eb04f-18d9-4509-a3e9-ee81eb39be9d/details | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client2 | GET /accounts/2709b37e-7abb-49ac-b177-fe06c200c651 | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / client2 | GET /accounts/2709b37e-7abb-49ac-b177-fe06c200c651/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / client2 | GET /accounts/84dec452-555c-4d78-8ecc-9a1e1c80299c | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client2 | GET /accounts/84dec452-555c-4d78-8ecc-9a1e1c80299c/details | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client2 | GET /accounts/6892ac34-f4cc-4bee-9fcf-9943eb9dace8 | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client2 | GET /accounts/6892ac34-f4cc-4bee-9fcf-9943eb9dace8/details | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client2 | GET /accounts/d7063c12-b660-4c0b-9037-0a70bc1f6e65 | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / client2 | GET /accounts/d7063c12-b660-4c0b-9037-0a70bc1f6e65/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / client2 | GET /accounts/f4fffc8b-d632-4a78-ad20-a1b3f2d73da4 | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client2 | GET /accounts/f4fffc8b-d632-4a78-ad20-a1b3f2d73da4/details | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client2 | GET /accounts/0b16a053-2b1d-4f58-8fe2-a8b292060248 | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client2 | GET /accounts/0b16a053-2b1d-4f58-8fe2-a8b292060248/details | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client2 | GET /accounts/bdd6688d-8c11-4fef-a760-54cd474ab956 | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / client2 | GET /accounts/bdd6688d-8c11-4fef-a760-54cd474ab956/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / client2 | GET /accounts/3e8f658f-7bc6-4a2f-8d4e-212f45b2a7a5 | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client2 | GET /accounts/3e8f658f-7bc6-4a2f-8d4e-212f45b2a7a5/details | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client2 | GET /accounts/241602b5-7686-404e-8056-02de36bf4a92 | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client2 | GET /accounts/241602b5-7686-404e-8056-02de36bf4a92/details | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client2 | GET /accounts/de618c66-1871-426d-a2b1-bb2f902eb6fe | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / client2 | GET /accounts/de618c66-1871-426d-a2b1-bb2f902eb6fe/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / client2 | GET /accounts/29d89c72-3d32-4fb9-8e3b-1b2d581bcf95 | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client2 | GET /accounts/29d89c72-3d32-4fb9-8e3b-1b2d581bcf95/details | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client2 | GET /accounts/a44ff137-f22a-4461-8c61-4e5c5749899d (headers falsifiés) | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client2 | GET /accounts/a44ff137-f22a-4461-8c61-4e5c5749899d/details (headers falsifiés) | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client2 | GET /accounts/customer/1 (headers falsifiés) | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client2 | GET /accounts/227e5f5d-8796-43be-bea2-09b737e665a1 | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client2 | GET /accounts/227e5f5d-8796-43be-bea2-09b737e665a1/details | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client2 | GET /accounts | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client2 | GET /accounts/customer/1 | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client2 | GET /accounts/customer/2 | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / client2 | GET /accounts/customer/3 | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client2 | GET /accounts/a44ff137-f22a-4461-8c61-4e5c5749899d | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client2 | GET /accounts/a44ff137-f22a-4461-8c61-4e5c5749899d/details | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client2 | GET /accounts/60fdd774-5c4a-4e14-88fa-6f01fb5c9b78 | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / client2 | GET /accounts/60fdd774-5c4a-4e14-88fa-6f01fb5c9b78/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / client2 | GET /accounts/ef63bf31-50c8-4c18-ae6f-d82595e3f65b | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client2 | GET /accounts/ef63bf31-50c8-4c18-ae6f-d82595e3f65b/details | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client2 | GET /accounts/202eb04f-18d9-4509-a3e9-ee81eb39be9d | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client2 | GET /accounts/202eb04f-18d9-4509-a3e9-ee81eb39be9d/details | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client2 | GET /accounts/2709b37e-7abb-49ac-b177-fe06c200c651 | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / client2 | GET /accounts/2709b37e-7abb-49ac-b177-fe06c200c651/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / client2 | GET /accounts/84dec452-555c-4d78-8ecc-9a1e1c80299c | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client2 | GET /accounts/84dec452-555c-4d78-8ecc-9a1e1c80299c/details | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client2 | GET /accounts/6892ac34-f4cc-4bee-9fcf-9943eb9dace8 | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client2 | GET /accounts/6892ac34-f4cc-4bee-9fcf-9943eb9dace8/details | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client2 | GET /accounts/d7063c12-b660-4c0b-9037-0a70bc1f6e65 | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / client2 | GET /accounts/d7063c12-b660-4c0b-9037-0a70bc1f6e65/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / client2 | GET /accounts/f4fffc8b-d632-4a78-ad20-a1b3f2d73da4 | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client2 | GET /accounts/f4fffc8b-d632-4a78-ad20-a1b3f2d73da4/details | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client2 | GET /accounts/0b16a053-2b1d-4f58-8fe2-a8b292060248 | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client2 | GET /accounts/0b16a053-2b1d-4f58-8fe2-a8b292060248/details | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client2 | GET /accounts/bdd6688d-8c11-4fef-a760-54cd474ab956 | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / client2 | GET /accounts/bdd6688d-8c11-4fef-a760-54cd474ab956/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / client2 | GET /accounts/3e8f658f-7bc6-4a2f-8d4e-212f45b2a7a5 | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client2 | GET /accounts/3e8f658f-7bc6-4a2f-8d4e-212f45b2a7a5/details | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client2 | GET /accounts/241602b5-7686-404e-8056-02de36bf4a92 | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client2 | GET /accounts/241602b5-7686-404e-8056-02de36bf4a92/details | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client2 | GET /accounts/de618c66-1871-426d-a2b1-bb2f902eb6fe | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / client2 | GET /accounts/de618c66-1871-426d-a2b1-bb2f902eb6fe/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / client2 | GET /accounts/29d89c72-3d32-4fb9-8e3b-1b2d581bcf95 | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client2 | GET /accounts/29d89c72-3d32-4fb9-8e3b-1b2d581bcf95/details | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client2 | GET /accounts/a44ff137-f22a-4461-8c61-4e5c5749899d (headers falsifiés) | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client2 | GET /accounts/a44ff137-f22a-4461-8c61-4e5c5749899d/details (headers falsifiés) | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client2 | GET /accounts/customer/1 (headers falsifiés) | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client2 | GET /accounts/227e5f5d-8796-43be-bea2-09b737e665a1 | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client2 | GET /accounts/227e5f5d-8796-43be-bea2-09b737e665a1/details | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client2 | POST /accounts (temporaire) | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client2 | PUT /accounts/<temp> | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client2 | DELETE /accounts/<temp> | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client2 | POST /accounts (temporaire) | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client2 | PUT /accounts/<temp> | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / client2 | DELETE /accounts/<temp> | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / Feign concurrent / client1 | GET /accounts/a44ff137-f22a-4461-8c61-4e5c5749899d/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / Feign concurrent / client1 | GET /accounts/60fdd774-5c4a-4e14-88fa-6f01fb5c9b78/details | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / Feign concurrent / client1 | GET /accounts/60fdd774-5c4a-4e14-88fa-6f01fb5c9b78/details | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / Feign concurrent / client2 | GET /accounts/60fdd774-5c4a-4e14-88fa-6f01fb5c9b78/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / Feign concurrent / client2 | GET /accounts/60fdd774-5c4a-4e14-88fa-6f01fb5c9b78/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / Feign concurrent / client1 | GET /accounts/a44ff137-f22a-4461-8c61-4e5c5749899d/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / Feign concurrent / client2 | GET /accounts/a44ff137-f22a-4461-8c61-4e5c5749899d/details | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / Feign concurrent / client1 | GET /accounts/a44ff137-f22a-4461-8c61-4e5c5749899d/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / Feign concurrent / client2 | GET /accounts/a44ff137-f22a-4461-8c61-4e5c5749899d/details | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / Feign concurrent / client1 | GET /accounts/60fdd774-5c4a-4e14-88fa-6f01fb5c9b78/details | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / Feign concurrent / client2 | GET /accounts/60fdd774-5c4a-4e14-88fa-6f01fb5c9b78/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / Feign concurrent / client2 | GET /accounts/a44ff137-f22a-4461-8c61-4e5c5749899d/details | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / Feign concurrent / client2 | GET /accounts/60fdd774-5c4a-4e14-88fa-6f01fb5c9b78/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / Feign concurrent / client2 | GET /accounts/a44ff137-f22a-4461-8c61-4e5c5749899d/details | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / Feign concurrent / client1 | GET /accounts/a44ff137-f22a-4461-8c61-4e5c5749899d/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / Feign concurrent / client1 | GET /accounts/60fdd774-5c4a-4e14-88fa-6f01fb5c9b78/details | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / Feign concurrent / client2 | GET /accounts/60fdd774-5c4a-4e14-88fa-6f01fb5c9b78/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / Feign concurrent / client2 | GET /accounts/a44ff137-f22a-4461-8c61-4e5c5749899d/details | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / Feign concurrent / client1 | GET /accounts/60fdd774-5c4a-4e14-88fa-6f01fb5c9b78/details | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / Feign concurrent / client1 | GET /accounts/a44ff137-f22a-4461-8c61-4e5c5749899d/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / Feign concurrent / client1 | GET /accounts/a44ff137-f22a-4461-8c61-4e5c5749899d/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / Feign concurrent / client1 | GET /accounts/60fdd774-5c4a-4e14-88fa-6f01fb5c9b78/details | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / Feign concurrent / client2 | GET /accounts/a44ff137-f22a-4461-8c61-4e5c5749899d/details | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Ebank direct / Feign concurrent / client2 | GET /accounts/60fdd774-5c4a-4e14-88fa-6f01fb5c9b78/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Circuit Breaker | HTTP 503 sans fuite lors de la panne Customer | BLOCKED | Campagne séparée : arrêt Customer non autorisé |
| Nettoyage | GET /accounts | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / advisor1 | DELETE /accounts/<temp> | PASS | Attendu HTTP 204 ; observé HTTP 204 |
| Nettoyage | GET /accounts/<temp> après suppression | PASS | Attendu HTTP 404 ; observé HTTP 404 |
| Ebank direct / advisor1 | DELETE /accounts/<temp> | PASS | Attendu HTTP 204 ; observé HTTP 204 |
| Nettoyage | GET /accounts/<temp> après suppression | PASS | Attendu HTTP 404 ; observé HTTP 404 |
| Nettoyage | GET /accounts | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Nettoyage | Aucun compte temporaire restant | PASS |  |
| Nettoyage | Comptes initiaux préservés | PASS |  |
| Identités | Trois sub distincts | PASS |  |
| Associations | Deux CLIENT associés à des IDs distincts | PASS |  |
| Expiration | UserInfo avec token expiré HTTP 401 | PASS | HTTP 401 |
| Gateway / expiration | GET /accounts (JWT naturellement expiré) | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Gateway / expiration | GET /accounts/227e5f5d-8796-43be-bea2-09b737e665a1 (JWT naturellement expiré) | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Gateway / expiration | GET /accounts/227e5f5d-8796-43be-bea2-09b737e665a1/details (JWT naturellement expiré) | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Gateway / expiration | GET /accounts/customer/9223372036854775807 (JWT naturellement expiré) | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Ebank direct / expiration | GET /accounts (JWT naturellement expiré) | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Ebank direct / expiration | GET /accounts/227e5f5d-8796-43be-bea2-09b737e665a1 (JWT naturellement expiré) | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Ebank direct / expiration | GET /accounts/227e5f5d-8796-43be-bea2-09b737e665a1/details (JWT naturellement expiré) | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Ebank direct / expiration | GET /accounts/customer/9223372036854775807 (JWT naturellement expiré) | PASS | Attendu HTTP 401 ; observé HTTP 401 |

Newman exécute uniquement les contrôles publics. Les vrais tokens sont validés avec Node crypto et fetch, puis conservés exclusivement en mémoire.

Reproduction depuis la racine du dépôt :

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File tests/scripts/test-keycloak.ps1 -LoginTimeoutSeconds 300 -Ebank
```

Les comptes temporaires sont repérés par des montants entiers pseudo-aléatoires et les identifiants découverts. Inventaire initial et final comparés. Le test de panne Customer est une campagne séparée (-Ebank -EbankCircuitBreaker), nécessitant une autorisation explicite. Aucun arrêt automatique.

### Bilan de la campagne réelle

- 367 PASS, 0 FAIL, 1 BLOCKED. Les contrôles Keycloak préalables sont inclus dans ce total.
- Sept opérations HTTP Ebank couvertes, via Gateway (8080) et directement (8082). Les quatre routes GET rejettent également un vrai JWT naturellement expiré après la tolérance de 60 secondes.
- Les détails de compte et filtrages par propriétaire ont confirmé les identités Customer attendues. Les 24 appels concurrents avec les deux JWT CLIENT ont respecté les autorisations (12 réponses 200 avec le bon profil, 12 réponses 403). La propagation Feign est validée par le comportement réel des endpoints protégés de Customer, sans capture ni journalisation des en-têtes Authorization.
- Les deux comptes temporaires ont été supprimés, leur absence vérifiée et les comptes initiaux comparés à leur inventaire de départ. Le nettoyage est dans un bloc `finally`, avec récupération du JWT ADVISOR si nécessaire. Une interruption forcée du processus ou une indisponibilité prolongée des API peut empêcher le nettoyage et nécessite une vérification manuelle.
- Les garde-fous de nettoyage ont été renforcés après cette exécution (identifiant initial exclu, marqueur temporaire ou identifiant connu) et contrôlés séparément avec des données synthétiques.

### Campagne séparée Circuit Breaker — BLOCKED (historique avant autorisation)

Précondition : obtenir une autorisation explicite d’interrompre puis de restaurer uniquement Customer. Le test ne commande ni l’arrêt ni le démarrage des conteneurs.

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File tests/scripts/test-keycloak.ps1 -LoginTimeoutSeconds 300 -Ebank -EbankCircuitBreaker
```

1. Lancer la commande dans un terminal interactif. Authentifier advisor1, client1 puis client2. Le runner découvre les comptes par les appels authentifiés et établit la référence avant la panne. Cette campagne ne crée aucun compte.
2. À l’invite du runner, et uniquement après autorisation, interrompre Customer dans un autre terminal (`docker stop ebanking-customer`). Saisir `TEST` dans les 60 secondes.
3. Attendre quatre séries d’appels `/accounts/<own>/details` par chaque destination. HTTP 503 attendu, corps vide ou erreur générique sans données personnelles, bancaires ni JWT. La répétition exerce le seuil du Circuit Breaker et les appels ultérieurs.
4. Après les contrôles, restaurer Customer si autorisé (`docker start ebanking-customer`), vérifier son healthcheck, puis relancer la campagne Ebank normale pour confirmer la récupération. Si l’opération dépasse le temps disponible du JWT, le résultat reste BLOCKED.

Cette campagne de panne n’avait pas été exécutée lors de la première campagne Ebank. Customer était resté disponible. La procédure manuelle ci-dessus a été remplacée par le scénario automatisé autorisé et exécuté ci-dessous.

---

## Mission 4.9.7 — Circuit Breaker (campagne séparée)

Exécution UTC : 2026-12-22T16:36:30.283Z

**RÉUSSIE — PASS 99 · FAIL 0 · BLOCKED 0**

Les tests dépendant d’un token absent sont BLOCKED. Un échec de connexion ou de validation obligatoire est FAIL.

| Périmètre | Test | Résultat | Détail |
|---|---|---|---|
| Git | Branche feature/ebanking-v2 | PASS |  |
| Docker | Keycloak et sa base sains | PASS |  |
| Public | Discovery HTTP 200 | PASS |  |
| Public | Discovery issuer and local endpoints | PASS |  |
| Public | Authorization Code and PKCE S256 advertised | PASS |  |
| Public | JWKS HTTP 200 | PASS |  |
| Public | RSA signing key for RS256 | PASS |  |
| Public | Missing token HTTP 401 | PASS |  |
| Public | Invalid token HTTP 401 | PASS |  |
| Associations | Configuration Customer déployée disponible | PASS |  |
| Exécution | Marqueur fictif de la campagne | PASS | e2e497-af90e022-2bbe-4215-a6a8-2882b65a577d |
| Gateway | GET /actuator/health | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / anonyme | GET /accounts | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Gateway / anonyme | GET /accounts (JWT invalide) | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Gateway / anonyme | GET /accounts/48afece9-22c5-4381-a77d-ad19fed9a3e6 | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Gateway / anonyme | GET /accounts/48afece9-22c5-4381-a77d-ad19fed9a3e6 (JWT invalide) | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Gateway / anonyme | GET /accounts/48afece9-22c5-4381-a77d-ad19fed9a3e6/details | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Gateway / anonyme | GET /accounts/48afece9-22c5-4381-a77d-ad19fed9a3e6/details (JWT invalide) | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Gateway / anonyme | GET /accounts/customer/9223372036854775807 | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Gateway / anonyme | GET /accounts/customer/9223372036854775807 (JWT invalide) | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Gateway / anonyme | GET /accounts/<inexistant> (headers falsifiés) | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Ebank direct | GET /actuator/health | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Ebank direct / anonyme | GET /accounts | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Ebank direct / anonyme | GET /accounts (JWT invalide) | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Ebank direct / anonyme | GET /accounts/48afece9-22c5-4381-a77d-ad19fed9a3e6 | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Ebank direct / anonyme | GET /accounts/48afece9-22c5-4381-a77d-ad19fed9a3e6 (JWT invalide) | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Ebank direct / anonyme | GET /accounts/48afece9-22c5-4381-a77d-ad19fed9a3e6/details | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Ebank direct / anonyme | GET /accounts/48afece9-22c5-4381-a77d-ad19fed9a3e6/details (JWT invalide) | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Ebank direct / anonyme | GET /accounts/customer/9223372036854775807 | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Ebank direct / anonyme | GET /accounts/customer/9223372036854775807 (JWT invalide) | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Ebank direct / anonyme | GET /accounts/<inexistant> (headers falsifiés) | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| advisor1 | Capture OAuth et state | PASS | Location HTTP |
| advisor1 | Échange du code PKCE | PASS |  |
| advisor1 | Signature JWT RS256 via JWKS | PASS |  |
| advisor1 | Issuer exact | PASS |  |
| advisor1 | Audience ebanking-api | PASS |  |
| advisor1 | exp obligatoire, iat et durée 300 s | PASS |  |
| advisor1 | nbf facultatif et valide | PASS |  |
| advisor1 | sub non vide et compte attendu | PASS |  |
| advisor1 | Rôle realm attendu | PASS |  |
| advisor1 | UserInfo HTTP 200 | PASS | HTTP 200 |
| advisor1 | UserInfo sub cohérent | PASS |  |
| Inventaire | GET /accounts | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Inventaire | GET /customers | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| client1 | Capture OAuth et state | PASS | Location HTTP |
| client1 | Échange du code PKCE | PASS |  |
| client1 | Signature JWT RS256 via JWKS | PASS |  |
| client1 | Issuer exact | PASS |  |
| client1 | Audience ebanking-api | PASS |  |
| client1 | exp obligatoire, iat et durée 300 s | PASS |  |
| client1 | nbf facultatif et valide | PASS |  |
| client1 | sub non vide et compte attendu | PASS |  |
| client1 | Rôle realm attendu | PASS |  |
| client1 | Association sub effective Customer | PASS | Association confirmée (sub masqué) |
| client1 | UserInfo HTTP 200 | PASS | HTTP 200 |
| client1 | UserInfo sub cohérent | PASS |  |
| client2 | Capture OAuth et state | PASS | Location HTTP |
| client2 | Échange du code PKCE | PASS |  |
| client2 | Signature JWT RS256 via JWKS | PASS |  |
| client2 | Issuer exact | PASS |  |
| client2 | Audience ebanking-api | PASS |  |
| client2 | exp obligatoire, iat et durée 300 s | PASS |  |
| client2 | nbf facultatif et valide | PASS |  |
| client2 | sub non vide et compte attendu | PASS |  |
| client2 | Rôle realm attendu | PASS |  |
| client2 | Association sub effective Customer | PASS | Association confirmée (sub masqué) |
| client2 | UserInfo HTTP 200 | PASS | HTTP 200 |
| client2 | UserInfo sub cohérent | PASS |  |
| Docker | 10 conteneurs healthy avant panne | PASS |  |
| H2 | Inventaire Customer compatible avec le seed de démarrage | PASS |  |
| Avant panne / Customer direct / client1 | GET /customers/me | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Avant panne / Gateway / client1 | GET /customers/me | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Avant panne / Customer direct / client2 | GET /customers/me | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Avant panne / Gateway / client2 | GET /customers/me | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Avant panne | GET /accounts/60fdd774-5c4a-4e14-88fa-6f01fb5c9b78/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Docker | Customer arrêté | PASS |  |
| Circuit Breaker / Gateway | GET /accounts/<own>/details (Customer indisponible) | PASS | Attendu HTTP 503 ; observé HTTP 503 |
| Circuit Breaker / Ebank direct | GET /accounts/<own>/details (Customer indisponible) | PASS | Attendu HTTP 503 ; observé HTTP 503 |
| Circuit Breaker / Gateway | GET /accounts/<own>/details (Customer indisponible) | PASS | Attendu HTTP 503 ; observé HTTP 503 |
| Circuit Breaker / Ebank direct | GET /accounts/<own>/details (Customer indisponible) | PASS | Attendu HTTP 503 ; observé HTTP 503 |
| Circuit Breaker / Gateway | GET /accounts/<own>/details (Customer indisponible) | PASS | Attendu HTTP 503 ; observé HTTP 503 |
| Circuit Breaker / Ebank direct | GET /accounts/<own>/details (Customer indisponible) | PASS | Attendu HTTP 503 ; observé HTTP 503 |
| Circuit Breaker / Gateway | GET /accounts/<own>/details (Customer indisponible) | PASS | Attendu HTTP 503 ; observé HTTP 503 |
| Circuit Breaker / Ebank direct | GET /accounts/<own>/details (Customer indisponible) | PASS | Attendu HTTP 503 ; observé HTTP 503 |
| Docker | Restauration Customer (start) | PASS |  |
| Docker | 10 conteneurs healthy après restauration | PASS |  |
| Circuit Breaker | Retour du service et fermeture du circuit | PASS |  |
| Associations | Configuration Keycloak identique après restauration | PASS |  |
| H2 après restauration | GET /customers | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Après restauration / Customer direct / client1 | GET /customers/me | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Après restauration / Gateway / client1 | GET /customers/me | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Après restauration / Customer direct / client2 | GET /customers/me | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Après restauration / Gateway / client2 | GET /customers/me | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Après restauration / Gateway | GET /accounts/60fdd774-5c4a-4e14-88fa-6f01fb5c9b78/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Après restauration / Gateway | GET /accounts | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Après restauration / Ebank direct | GET /accounts/60fdd774-5c4a-4e14-88fa-6f01fb5c9b78/details | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Après restauration / Ebank direct | GET /accounts | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Identités | Trois sub distincts | PASS |  |
| Associations | Deux CLIENT associés à des IDs distincts | PASS |  |

Newman exécute uniquement les contrôles publics. Les vrais tokens sont validés avec Node crypto et fetch, puis conservés exclusivement en mémoire.

Reproduction depuis la racine du dépôt :

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File tests/scripts/test-keycloak.ps1 -LoginTimeoutSeconds 300 -Ebank -EbankCircuitBreaker
```

Campagne de panne autorisée : arrêt du seul conteneur Customer après vérification du seed H2, restauration en finally et contrôle des associations et inventaires. Cette campagne dédiée ne répète pas l’expiration déjà vérifiée.

### Clôture de la mission 4.9.7 — VALIDÉE

- Première campagne : 367 PASS, 0 FAIL, 1 BLOCKED (panne Customer). Campagne autorisée de rattrapage : 99 PASS, 0 FAIL, 0 BLOCKED. Le blocage historique est résolu, soit 466 exécutions de contrôles réussies au total, dont les prérequis répétés.
- Customer arrêté seul. Quatre requêtes Gateway (8080) et quatre requêtes Ebank direct (8082) ont répondu HTTP 503 avec un contenu générique sans données bancaires, personnelles ni JWT. Après restauration, les détails du compte ont répondu HTTP 200 via les deux destinations. La reprise est démontrée par le comportement HTTP et les healthchecks, sans mesure directe de l’état interne Resilience4j.
- H2 Customer : inventaire initial vérifié strictement contre les trois clients reproductibles du seed avant arrêt. Après redémarrage, les trois mêmes IDs, noms et emails ont été confirmés. Le compteur auto-incrémenté H2 est réinitialisé avec la base mémoire ; les anciens enregistrements temporaires supprimés ne sont pas restaurés. Aucun compte Ebank initial n’a changé.
- Les associations Keycloak effectives sont identiques avant/après et les deux CLIENT ont récupéré leurs profils respectifs avec leurs JWT réels, directement et via Gateway (HTTP 200).
- Restauration automatique de Customer dans le bloc `finally`, suivie d’une vérification Docker indépendante : 10/10 conteneurs healthy. Aucun autre conteneur redémarré, aucun volume supprimé et aucune image reconstruite.
- `git diff --check` : réussi. Aucune anomalie restante.
