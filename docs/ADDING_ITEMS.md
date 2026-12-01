# Adding your mod's items to Shopkeeper

Shopkeeper can sell your mod's items with **no code dependency**. You add one JSON file to your jar. If Shopkeeper is installed it picks the file up; if it isn't, nothing reads the file and nothing happens.

## 1. Drop in the file

Put it at this path in your resources (so it ends up at the root of your jar):

```
src/main/resources/shopkeeper/integration.json
```

Shopkeeper looks through every loaded mod for `shopkeeper/integration.json` when the server starts and on `/shop reload`.

## 2. Format

```json
{
  "items": [
    {"id": "copperbucket:copper_bucket", "tier": "underground", "buy": 60, "sell": 20, "maxStack": 16},
    {"id": "copperbucket:copper_nugget", "tier": "basics", "buy": 4}
  ],
  "tiers": [
    {"id": "copper", "name": "Copper", "unlockPrice": 300, "icon": "copperbucket:copper_bucket"}
  ]
}
```

These are the same field names as `config/shopkeeper.json`.

**Items**

| Field | Required | Meaning |
|---|---|---|
| `id` | yes | Item id, e.g. `yourmod:thing` |
| `tier` | yes | Which tab it goes in (see below) |
| `buy` | yes | Price to buy one, greater than 0 |
| `sell` | no | Price the shop pays for one. Must be less than `buy`; `0` means it can't be sold back. If you leave it out, it's the server's `sellFraction` (30% by default) of `buy`, rounded down, minimum 1 |
| `maxStack` | no | Most you can buy in one click (shift-click or the Buy 16/64 buttons), 1-99. Leave it out to use the item's normal stack size |

**Tiers** (optional)

Your mod can add its own tier, for example a "Copper" tab for all your copper items. You can also put items in one of the default tiers: `basics`, `underground`, `deep` and `rare`.

| Field | Meaning |
|---|---|
| `id` | Tier id that your items use in `tier` |
| `name` | Tab name shown in the shop |
| `unlockPrice` | One-time unlock cost, 0 or more |
| `icon` | Item id used as the tab icon |

New tiers go after the existing ones. The top row of the shop shows 4 tier tabs at a time. When there are more than 4 tiers, the balance slot (the 5th slot in the top row) becomes a scroll button. Click it for the next tiers and right-click it for the previous ones. Your balance is then shown in that button's tooltip. The shop supports up to 32 tiers in total. If that limit is already reached, your tier is skipped with a warning, and so are the items in it.

Players unlock your tier the same way as the others. With `"unlockPrice": 0` it is open for everyone right away.

## 3. Let players turn it off

Shopkeeper checks `config/<yourmodid>.json` for one key:

```json
{"addToShop": true}
```

- `"addToShop": false`: your items are not added.
- File missing, key missing, or file unreadable: your items **are** added. If the file can't be read, Shopkeeper logs a warning.

Shopkeeper only reads this file and never writes to it. We recommend that your mod creates it (or adds the key to the config file you already have) with `"addToShop": true`, so players can find the switch.

## 4. Override rules

- **`config/shopkeeper.json` always wins.** If an item id is already in there, your entry is ignored. Server owners who want a different price can copy your entry into `shopkeeper.json` and edit it.
- If two mods add the same item, the mod whose id comes first alphabetically wins.
- A tier id that already exists is not replaced.
- Each tier holds at most 450 items. Anything past that is skipped with a warning.
- The usual price rules apply, so a Daily HOT or SALE deal on your item can never be used to make a profit.

## 5. Reload

Change your file (or the toggle) and run `/shop reload` as an operator. No restart needed. `/shop integrations` lists every mod that added items, how many items and tiers each one added, and which mods are switched off.

## 6. Troubleshooting

Look for lines starting with `Shop:` in `logs/latest.log`:

| Log line | Meaning |
|---|---|
| `[INFO] Shop: added 3 items from yourmod` | Loaded. Items already in `shopkeeper.json` aren't counted |
| `[INFO] Shop: integration from yourmod disabled (addToShop is false)` | Your config toggle is off |
| `[ERROR] Shop: yourmod integration is invalid JSON: ...` | The whole file was skipped. Fix the JSON |
| `[ERROR] Shop: yourmod integration items[2] buy must be greater than 0` | Only that entry was skipped |
| `[WARN] Shop: yourmod integration items[0] 'yourmod:x' skipped: unknown tier 'foo'` | Typo in `tier`, or your tier was skipped |
| `[WARN] Shop: yourmod integration tiers[0] tier 'copper' skipped: ...` | The shop already has 32 tiers |
| `[WARN] Config item 'yourmod:x' is not a known item id` | The id isn't registered (typo, or the item is disabled) |

A broken integration file never stops the shop from starting. The rest of the shop loads as normal.
