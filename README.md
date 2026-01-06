# PayToggle

**PayToggle** is a lightweight, Redis-backed Minecraft plugin that gives players fine-grained control over **payments** and **payment alerts**, with full support for **Vault**, **PlaceholderAPI**, and **cross-server networks** (Velocity / multi-Paper).

It is designed to be:
- ✅ Safe for large networks
- ✅ Silent when configured (empty messages/sounds = no output)
- ✅ Respectful of player preferences
- ✅ Compatible with RedisEconomy (optional)

---

## ✨ Features

### 💸 Payment Controls
- Players can **enable / disable receiving payments**
- Payments are blocked cleanly if the receiver has them disabled
- Supports `/pay` interception so other plugins can’t bypass it

### 🔔 Payment Alerts
- Players can toggle **payment alerts** independently
- Alerts control **both messages and sounds**
- If alerts are disabled:
  - ❌ No chat message
  - ❌ No action bar
  - ❌ No sound
  - ❌ No cross-server notification

### 🌐 Cross-Server Support
- Uses **Redis Pub/Sub** to notify players across servers
- Alerts are only published if the receiver has alerts enabled
- Offline players receive alerts when they log in (if enabled)

### 🔊 Sound & Message Safety
- If a **message is empty** in config → it is not sent
- If a **sound key is empty** in config → it is not played
- No console spam, no errors, no surprises

---

## 📦 Dependencies

### Required
- **Vault**
- **PlaceholderAPI**

### Optional
- **RedisEconomy** (for multi-currency placeholders)

---

## 🧾 Commands

| Command | Description | Permission |
|------|------------|------------|
| `/pay <player> <amount>` | Pay another player | `paytoggle.use` |
| `/paytoggle` | Toggle receiving payments | `paytoggle.use` |
| `/paytoggle on/off/toggle` | Explicit payment control | `paytoggle.use` |
| `/paytoggle reload` | Reload config | `paytoggle.admin` |
| `/payalerts` | Toggle payment alerts | `paytoggle.alerts` |

### Console Support
- `/paytoggle reload` **works from console**
- Console bypasses permissions (standard Bukkit behavior)

---

## 🔐 Permissions

```yml
paytoggle.use:
  default: true

paytoggle.alerts:
  default: true

paytoggle.admin:
  default: op

## 🧩 Placeholders (PlaceholderAPI)

PayToggle provides several placeholders via PlaceholderAPI.

### Payment Toggle
- `%paytoggle_enabled%` → `Enabled` / `Disabled`
- `%paytoggle_enabled_bool%` → `true` / `false`

### Payment Alerts
- `%paytoggle_alerts%` → `Enabled` / `Disabled`
- `%paytoggle_alerts_bool%` → `true` / `false`

### Balances (Vault)
- `%paytoggle_balance%`
- `%paytoggle_balance_fmt%`
- `%paytoggle_balance_commas%`
- `%paytoggle_balance_short%`
- `%paytoggle_currency_singular%`
- `%paytoggle_currency_plural%`

> These use Vault’s default economy provider.

### Balances (RedisEconomy – optional)
- `%paytoggle_balance_<currency>%`
- `%paytoggle_balance_short_<currency>%`
- `%paytoggle_currency_symbol_<currency>%`

> These placeholders only work if RedisEconomy is installed.  
> If RedisEconomy is not present, they safely return an empty string.

---

## ⚙️ Configuration Highlights

### Sounds

```yml
pay:
  send_sound: "BLOCK_NOTE_BLOCK_HAT"
  receive_sound: "ENTITY_EXPERIENCE_ORB_PICKUP"
  not_sent_sound: "ENTITY_VILLAGER_NO"
  toggle_sound: ""