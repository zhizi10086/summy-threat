# Summy Threat KubeJS API

> 适用版本：Minecraft 1.20.1 Forge，KubeJS `2001.6.5-build.16` 及以上。
> KubeJS 是可选依赖；未安装时 ST 行为不变，也不会加载 KubeJS 类。

## 入口

- `server_scripts`：全局 `SummyThreat`、`SummyThreatConfig`、`SummyThreatRules`、`SummyThreatEvents`。
- `client_scripts`：只读 `SummyThreat`，用于查询已同步的自定义能力/原型名称和颜色。
- ST 的 Java API 位于 `com.summy.threat.api`。

## 难度规则：SummyThreatRules

在 `kubejs/server_scripts/` 下新建 `threat_rules.js`，在文件顶层声明规则。仅此入口可声明；不在事件回调、客户端脚本或启动脚本中调用。

```js
// 分类名：normal、eximus、leader、boss。各表只写要覆盖的点位，默认 TL0～20。
SummyThreatRules.category('normal', {
  health: { 3: 2.5, 20: 40 },
  attack: { 20: 14.5 },
  armor: { 20: 28 },
  toughness: { 20: 15 }
})

// 僵尸固定 TL3：读取上面的普通档生命倍率，单独设定护甲。
SummyThreatRules.entity('minecraft:zombie', { tl: 3, attributes: { armor: 8 } })

// 五阶火龙：限定阶段、指定 Boss 档和独立属性；没装冰火也可加载脚本。
SummyThreatRules.entity('iceandfire:fire_dragon', {
  when: { minDragonStage: 5, maxDragonStage: 5 },
  kind: 'boss', tl: 20,
  attributes: { health: 4200, attack: 64, armor: 48, toughness: 24 }
})

// 彻底退出 ST 缩放；不同于仍接管但固定在 TL0。
SummyThreatRules.entity('minecraft:witch', { participation: 'native' })
```

- `health`、`attack` 的表值是直接使用的倍率，`armor`、`toughness` 是属性点。逐实体的 `curves` 同样按 TL 填；`attributes` 则四项都用属性点。保留装备及原模组各自的附加修饰；没有攻击属性的实体不会凭空取得该属性。独立技能倍率、原模组固定伤害公式及限伤接口仍按各自规则处理。
- 同一字段按 `attributes → 逐实体单点 → 逐实体分段 → 分类单点 → 分类分段 → TOML／内置` 的顺序读取。一个 ID 可声明多条：条件越多越后应用，条件数相同则后声明覆盖相同字段。可选条件还有 `dimension: 'minecraft:overworld'`、`source: 'natural'`；生成来源用 Forge 的小写生成类型，未记录时可用 `unknown`。目标写完整实体 ID。
- `participation: 'scaled'` 可主动接管默认不参与或仅允许普通档的单位；区域首领至少 TL10，刷怪笼仍走普通档。全局停用接管仍有效；静域继续阻止自动生成的威胁等级。旧 `SummyThreatConfig` 写盘接口和 `preScale` 的取消仍有效；明确写入的脚本身份与 TL 优先于事件中的身份与 TL 改值。
- `/reload` 或 `/kubejs reload server_scripts` 重新收集完整规则；顶层脚本出错或规则值非法时，保留上一份规则。删除声明后成功重载，实体恢复进入覆盖前的默认分级和等级；已加载与回读实体重新应用时保留当前生命比例。同一份规则重载不会重抽技能或回满生命。规则不会写回 TOML。

### 手动开放 TL20 以上

服务端存档的 `summy_threat-server.toml` 中设置 `difficulty.max_tl`（默认 20，范围 20～9999）。它只开放等级域；内置自动选级、PCF 和 CDF 仍为 0～20。`difficulty.global_tl` 保留 -2 停用、-1 自动，也可固定到 0～最高 TL。调低上限前先撤销越界的固定值、点位和分段，再重载脚本。变更两项配置可用 `SummyThreatConfig.setMany` 一次提交。

以下是独立示例，先把上限设为 50，再加载脚本。这里的普通生命是倍率：默认 TL20 为 41，TL24/25/26 分别为 57/70/65；僵尸 TL25 则取 65。

~~~js
SummyThreatRules.category('normal', {
  health: { 25: 70 },
  segments: { health: [
    { from: 21, to: 30, type: 'linear', slope: 4 },
    { from: 31, type: 'linear', slope: 2 }
  ] }
})
SummyThreatRules.entity('minecraft:zombie', { tl: 25, curves: { health: { 25: 65 } } })
~~~

- 分类和实体的 `segments` 均可写 health、attack、armor、toughness。每个字段从 21 开始，整数区间首尾均含、连续无重叠。末段省略 to 会随上限扩展；明确写了终点时，后面沿末级增量线性续接。
- 首段的 base 是 TL20 起算值，省略时按实体和类别读取原生 TL20 值。设 d = TL − from + 1，B 为上段末值。linear 为 B + slope × d；exponential 为 B × ratio^d（ratio > 0）；constant 保持 B。递减段须在首段写 base。单点只覆盖本级。
- 不写高段时，普通生命每级 +3.50、攻击 +1.56，共享生命 +4.90、攻击 +1.93，均先接表再算生态系数。技能仍以 TL20 为基准。最高生命由 `growth.attribute_caps.max_health_max_value` 单独控制；极高等级下须自行检查属性截断、浮点精度及模组兼容。
- 冷启动先收集声明，读到存档配置后再校验。非法重载保留此前有效规则；若某个实体的实际基准导致段值越界，该属性回退下层并记日志。只改上限会保留受限实体的原请求等级和剩余血盾比例，不会把低级怪直接升满。

### 技能池与固定授予

分类和逐实体规则都可附加 `skills`。按已生效的身份继承分类，再由逐实体规则覆盖。不同声明可分别修改同一技能的权重或开关。

```js
SummyThreatRules.category('normal', {
  skills: {
    tl: {
      pool: ['swift', 'regeneration', 'strength'],
      weights: { swift: 2, regeneration: 0 },
      enabled: { strength: false }
    }
  }
})

// 此处仍可固定零权重的再生；空池清掉继承的随机候选。
SummyThreatRules.entity('minecraft:zombie', {
  skills: { tl: { pool: [], fixed: ['regeneration'] } }
})

// 只给五阶火龙授予巨龙之鳞，其他阶段不读取这条规则。
SummyThreatRules.entity('iceandfire:fire_dragon', {
  when: { minDragonStage: 5, maxDragonStage: 5 },
  skills: { resistance: { fixed: ['ancient_dragon_scales'] } }
})
```

| 子组 | 作用 | 固定槽位 |
|---|---|---:|
| `tl` | 普通 TL 能力；默认随机仅普通和卓越者 | 5 |
| `archetype` | 卓越者原型；空池只停用原型，卓越护盾独立保留 | 1 |
| `leader` | 区域首领能力；随机优先选一项光环，再抽第二项；无可抽光环时只抽一项主动能力 | 2，至多 1 项主动 |
| `boss` | Boss 常规能力 | 3 |
| `action` | 传奇动作 | 1 |
| `resistance` | Boss 传奇抗性升级；`legendary_resistance` 是原池的无升级选项 | 1 |
| `base_resistance` | 基础传奇抗性；支持开关和基础击退抗性参数，无基础传抗时也不运行升级 | — |

- `pool` 限制自动候选，`[]` 清除继承的随机池。`weights` 覆盖对应技能的相对抽取权重，`0` 只让它退出新抽取，已授予的能力仍有效。
- `fixed` 替换整个对应槽位并跳过随机与 TL 解锁，`[]` 明确不授予。`enabled: { 技能ID: false }` 同时阻止随机、固定和手动授予生效。固定规则优先于手动选择；移除固定后恢复仍能使用的原选择。
- 固定普通 TL 能力或通用传奇动作可跨身份授予。卓越原型、区域首领能力、Boss 能力与升级仍需要对应载体；物种专属技能、原生战斗保护及生态总开关继续检查。规则不会靠授予技能改变实体身份。未知技能 ID 会拒绝整次重载；引用自定义能力或原型时，在同一次服务器脚本加载中注册该 ID。
- 重载会中断被移除的正式施法；未改变的选择保留。传奇动作沿用原冷却截止刻，基础传抗停用时移除保护与光边。已经结算的伤害、已授予且由受益者持有的冰盾按各自规则处理。

### 技能伤害与触发参数

技能数值写在 `skills.<子组>.params.<技能 ID>` 下。按生效分类和施法者 ID 逐字段覆盖，优先级为逐实体 → 分类 → TOML／内置值。参数声明不会授予技能或改变抽取。可与同一子组的 `pool`、`fixed`、`weights`、`enabled` 并用。

```js
SummyThreatRules.category('leader', {
  skills: { leader: { params: { hunt_ray: {
    damage_base: 65, windup_ticks: 30, range: 18, cooldown_ticks: 190
  } } } }
})

// 只在尸壳是区域首领且实际具备猎杀射线时生效，其余三项继承。
SummyThreatRules.entity('minecraft:husk', {
  skills: { leader: { params: { hunt_ray: { damage_base: 52 } } } }
})
```

| 子组 | 可覆盖的技能和字段 |
|---|---|
| `tl` | `regeneration.heal_percent`；`ember`、`thorns`、`death_burst` 的 `damage_ratio`；`thorns.cooldown_ticks`；`necro_reinforcement.trigger_chance`（仍需达到 TOML 设定的最低 TL、是合格亡灵且有可召唤位置）。 |
| `archetype` | `flame`、`poison`、`storm`、`shock`、`vampire`、`magnet` 的 `damage_base`；除 `poison` 外同组五项可设 `cooldown_ticks`；除 `shock` 外这六项可设 `radius`；`storm.wave_interval_ticks`。电涌的半径指单次落雷，间隔不改变第一波起手。 |
| `leader` | `tectonic_rupture`、`armor_breaker`、`hunt_ray`、`gravity_pulse`、`phase_lunge`、`iron_guard`、`collapse_field` 的 `damage_base` 与 `cooldown_ticks`；`hunt_ray` 另可设 `windup_ticks` 与 `range`，起手和弹道共用射程。 |
| `boss` | `verdict_ray`、`collapse_mark`、`sundering_ring`、`gravity_tether`、`chain_punishment`、`wing_gale`、`sculk_sonic`、`skull_barrage` 的 `damage_base`、`windup_ticks`、`cooldown_ticks`；`reactive_carapace`、`dominion_roar`、`prismatic_scale`、`withering_shroud`、`sculk_carapace` 可设起手、冷却和 `duration_ticks`。 |
| `action` | 所有传奇动作可设 `cooldown_ticks`；有直接伤害的动作可设 `damage_base`。`jade_light` 另可设 `windup_ticks`、`duration_ticks`（仅生效段）和 `radius`。翠玉的基础伤害仍按连续命中叠乘。 |
| `resistance` | `dragonheart_ignition`、`deepdark_resonance` 的 `duration_ticks`，后者也可设 `cooldown_ticks`。已有保护窗口按触发时记录的截止刻走完。 |
| `base_resistance` | `base.knockback_resistance`，0～1，直接覆盖基础传抗这项的击退抗性加成。 |

- `damage_base` 为缩放前伤害点（0～10000），仍走该技能原有 TL、生态档、合法目标和减伤规则。`damage_ratio` 为倍率（0～10，`0.1` = 10%）；再生的 `heal_percent` 为最大生命百分数（0～100，`2` = 2%）；`trigger_chance` 为 0～1。
- 计时必须写整数刻。起手为 20～200，冷却为 0～12000（0 不额外等待，本次施法或技能自有门槛仍有效），电涌波间隔为 10～200。通常持续为 0～12000；翠玉生效段为 1～900。范围单位为格：射程 0.25～48，半径 0.25～32，翠玉半径上限 4。
- 成功重载后，新一轮施法取新参数，已起手的伤害、时间和本次配置的范围沿用起手快照；已登记的冷却截止刻不重算。被移除或禁用的技能继续按原规则清场。剧毒光环、再生和基础传抗等持续被动在下次刷新时读新值。删除声明并重载即可回到 TOML 或内置值，无需重启。
- 其余开放的全局技能与数值见游戏配置页的「怪物技能」，也可通过 ThreatConfigApi 读写 TOML 键。自然权重为 0 时只退出默认抽取；已获得和脚本指定的技能仍保留。
- 不认识的技能／字段、非有限数或越界值会回滚整次规则重载。只开放表中列出的字段；其余技能常量、贴图、第三方原生技能和玩家快捷测试的预设未纳入本接口。`NONE` 仍停用正式 ST 技能。

### 护甲减伤与盔甲重填

```js
// 普通命中示例：玩家使用自己的分母，非玩家可用档位压缩后的 EA。
SummyThreatRules.armorFormula('player', (armor, toughness, damage, ea) =>
  Math.min(0.85, ea / (ea + 25)))
SummyThreatRules.armorFormula('monster', (armor, toughness, damage, ea, scaledEa) =>
  0.8 * Math.sqrt(Math.min(scaledEa, 100) / 100))

// 按标签设置某一槽位，再单独覆盖钻石胸甲的护甲；韧性仍继承上条。
SummyThreatRules.armorItem('#pack:metal_armor', { slot: 'chest', armor: 12, toughness: 4 })
SummyThreatRules.armorItem('minecraft:diamond_chestplate', { armor: 16 })
```

- 公式返回减伤比例（`0.25` = 25%）；参数依次为穿甲后的护甲、韧性、进入护甲阶段的伤害、原始有效护甲 `ea`、用于内置公式的有效护甲 `scaledEa`、内置公式算出的减伤比例。玩家的两种 EA 相同；怪物侧与内置逻辑一致，适用于非玩家的 `LivingEntity`。按命中执行，建议只做数值运算。函数抛错或返回非数值、非有限值或超出 0～1 时，本笔回退内置公式并记录首次错误。
- 两条公式分别替换现有 ST 护甲曲线。关闭 `defense.damage_reduction.enable_custom_armor_formula` 时沿用原版流程；带绕甲标签的伤害及保留原设的实体不会调用脚本公式。护甲减伤穿透、保护附魔、抗性与吸收仍按其原有阶段结算。
- `armorItem` 的护甲和韧性单位为属性点，可单独设置，`0` 是有效覆盖。每个字段独立匹配：物品 ID 优先于标签；同类中明确指定槽位的优先；同优先级后声明覆盖。槽位可选 `head`、`chest`、`legs`、`feet`，省略时仍只应用到物品实际穿戴的盔甲槽位。可选模组的不存在的 ID 或标签不会报错。
- 重填仅替换玩家穿戴时的基础贡献，优先于内置盔甲表。卓越、星渊、物品 NBT 和其他模组的独立修饰继续叠加；若某模组只提供独立的装备修饰而没有可识别的基础修饰，则脚本值与其独立修饰相加。成功重载后在线穿戴值和原版物品提示会刷新；移除规则后恢复基础值。两种规则不写回 TOML。

## CDF、PCF 与自动 TL

三项可以单独声明。未写的选项和函数继续用当前配置及内置算法，不会写回 TOML。下列接口适用于 Forge 1.20.1。

```js
// CDF 增长每次多加 0.25；衰减用内置公式，只改参数。
SummyThreatRules.cdf({ decayRate: 0.0003 }, (value, target, rate, fallback) =>
  Math.min(20, fallback + 0.25))

// PCF 保留计分和追踪；只改普通怪的多人选值。
SummyThreatRules.pcf({ smoothing: 0.5 }, null, (kind, scores, min, max, fallback) =>
  kind === 'normal' ? (min + max) / 2 : fallback)

// 只改自动 TL；例：普通怪额外加一级，但保留近零难度。
SummyThreatRules.tl((entity, kind, source, region, pcf, cdf, fallback) =>
  kind === 'normal' && fallback > 0 ? Math.min(20, fallback + 1) : fallback)
```

| 入口 | 可独立指定的选项 |
|---|---|
| `cdf(options)` | `enabled`；`riseRate`、`decayRate`、`decayFloorRatio`、`legacyChunkInitRatio`、`killRiseBonus`、`killRiseMaxBonus`、`deathRisePenalty` 均为 0～1；`deathPenaltyDuration` 是 0～100000 秒的整数。 |
| `pcf(options)` | `enabled`；`equipmentWeight`、`bossWeight`、`explorationWeight`、`resourceWeight`、`smoothing`、`normalMinWeight`、`eximusHighWeight` 均为 0～1；`playerRadius` 为 1～512 格整数；`resetLockDays` 为 0～1000 游戏日整数；`resetLockCap` 为 0～20。四项计分权重直接参与求和，不自动归一化。 |

`cdf(options, rise, decay, kill, death)` 与 `pcf(options, score, group)` 可用 `null` 跳过槽位；只传第一个函数也可以。回调在服务端主线程执行，应只读取所需信息并返回计算结果。`fallback` 是应用本次参数后，内置算法算出的默认结果。相同回调槽重复声明时以最后一个函数为准。

| 函数 | 参数顺序 | 返回 |
|---|---|---|
| CDF 增长 | `value, target, rate, fallback` | 新 CDF，0～20；每秒计算一次，`target` 是同区块最高有效 PCF，`rate` 已计击杀和死亡。 |
| CDF 衰减 | `value, peak, ticks, rate, floor, fallback` | 衰减后 CDF，0～20；`ticks` 为累计空置游戏刻，`floor` 为内置衰减下限。应按经过刻数计算，避免查询频率影响结果。 |
| CDF 击杀 | `bonus, player, killed, fallback` | 本次停留的新击杀加成，0～1，仍受 `killRiseMaxBonus` 限制。 |
| CDF 死亡 | `remaining, player, fallback` | 新的死亡惩罚剩余时间，0～2000000 刻的整数；0 清除。 |
| PCF 计分 | `player, equipment, boss, exploration, resources, fallback` | 平滑及创世纪重置保护前的目标分，0～20。 |
| PCF 多人 | `kind, scores, min, max, fallback` | 选用的 PCF，0～20；`scores` 是分数数组的副本，通过 `scores.length` 和 `scores[index]` 访问。无人时为 0；自动生成时无阶玩家先按 0 计入，仅有无阶玩家时沿用 0。 |
| 自动 TL | `entity, kind, source, region, pcf, cdf, fallback` | 0～`difficulty.max_tl` 整数；`fallback` 仍为 0～20。`source` 是小写生成原因，可能为 `unknown`；`region` 是区域 ID。 |

- 单独关掉一项时，默认自动 TL 只使用仍开启的另一项；都关闭时默认自动 TL 为 0。自定义自动 TL 的停用输入为 0，仍可返回自定义等级。脚本停用时暂停对应的内置记账和周期更新，查询返回 0，写入不生效。CDF 的有效时间暂停，重新启用会开启新停留，旧区块及玩家记录仍可恢复。PCF 恢复正常实时装备计分，但停用期间的击杀、拾取和探索事件不补记。
- 生态 `NONE`、全局关闭接管、静域自动免阶、原生参与检查及区域首领 TL10 门槛继续执行。全局固定 TL 跳过自动计算；逐实体固定值沿用现有优先级。自动公式重载影响后续需要选级的实体，已存档的 TL 不会因重载批量重抽。
- 运行时返回非法值或抛错，该次计算取 `fallback`，每个回调每次加载只报一次。任何非法声明使整次规则重载回滚。`/reload` 和 `/kubejs reload server_scripts` 都可用于应用或撤销规则。

如果要改用固定等级，可以用下面的脚本**替换**上面的示例：

```js
SummyThreatRules.cdf({ enabled: false })
SummyThreatRules.pcf({ enabled: false })
SummyThreatRules.entity('minecraft:zombie', { tl: 3, attributes: { health: 63 } })
SummyThreatRules.entity('twilightforest:minotaur', { kind: 'normal', tl: 10 })
SummyThreatRules.entity('iceandfire:fire_dragon', {
  when: { minDragonStage: 5 }, tl: 20,
  skills: { resistance: { fixed: ['ancient_dragon_scales'] } }
})
```

### 卓越升级与星渊棱晶

同样在 `server_scripts` 顶层声明。无声明时沿用原来的两阶、双槽、材料和词条。以下示例增加第三阶、开放第三个槽，并为近战新增一个命中词条。

```js
SummyThreatRules.equipment({
  maxLevel: 3,
  slots: { 3: 3 },
  items: { 'minecraft:stick': 'melee', '#pack:excluded_tools': 'disabled' },
  operations: { upgrade_i: { addition: 'minecraft:quartz' } },
  abilities: { star_brand: 3 },
  values: { armor_bonus: 4, 'armor.astral_plating.armor_value_per_stack': 5 },
  pools: { melee: ['prism_edge', 'arcane_edge', 'pack:edge'] },
  weights: { 'pack:edge': 2 },
  tiers: { 'pack:edge': 't1' }
})

SummyThreatRules.prismAffix('pack:edge', {
  category: 'melee', tier: 't2', name: '练习锋刃',
  description: '命中时附加 3 点伤害。', value: 3
}, (wearer, victim, source, amount, value) => amount + value)
```

- `equipment`、`prism` 控制子系统开关。`maxLevel` 范围为 0～16，`slots` 每阶可设置 0～8 个槽。未填 I、II 阶分别为 1、2 槽；III 阶起继承最近一阶的槽数。已保存阶数和棱晶不随重载改写。
- `items` 的键为物品 ID 或 `#标签`，值为 `armor`、`melee`、`ranged` 或 `disabled`。物品 ID 优先；重复命中多个标签时按标签 ID 排序取首项。原版护甲槽、投射物及既有武器适配的运行条件仍适用；加入物品不会为其添加发射能力。
- `operations` 支持 `upgrade_i`、`upgrade_ii`、`embed_prism`、`refresh_standard`、`refresh_advanced`、`disassemble_all`。`upgrade_ii` 用于 I 以上的逐阶升级。可改 `template`、`addition` 和 `enabled`；模板与材料可用物品 ID 或 `#标签`，`addition: "empty"` 表示空格，镶嵌材料固定为棱晶。拆卸可加自定义材料组合，原版回响碎片 + 紫水晶碎片始终可拆回所有已镶嵌棱晶。
- `abilities` 以最早生效阶段设置固定能力，`0` 停用。键：`clear_sight`、`emergency_mending`、`slowness_guard`、`star_stride`、`durability`、`star_brand`、`far_star_mark`。固定属性键为 `armor_bonus`、`toughness_bonus`、`knockback_bonus`、`melee_damage_multiplier`、`melee_attack_speed_bonus`、`ranged_damage_multiplier`、`ranged_velocity_multiplier`。例如伤害 `1.1` 是 1.1 倍、攻速 `0.1` 是加 10%。其余 `values` 沿用服务端 `equipment` 下各键的相对路径：能力数值去掉 `eximus_equipment.` 前缀，星渊词条数值去掉 `star_prism.values.` 前缀，刷新品级权重使用 `standard_tier_i_weight` 等六个原键。自定义词条数值可用 `custom.pack:edge` 覆盖。
- `pools` 可替换一系的随机池，空数组关闭该系抽取；三系都有候选才会揭示或刷新。`weights` 为抽取权重，`0` 只禁止后续抽取。`affixes: { id: false }` 则暂停词条。`tiers` 接受 `t1`、`t2`、`t3`，影响抽取和颜色。未指定的自定义词条权重为 0。
- `prismAffix` 可提供客户端显示名和描述。服务端可选回调返回本段伤害；近战主目标、远程投射物传受击目标，护甲传攻击者（无生物伤源可为 `null`）。异常或非法返回值保留进入该回调前的伤害。本入口只开放伤害回调。
- 缩槽、关闭装备或移除词条后，受影响的旧棱晶暂停生效，仍可拆卸。恢复槽位及同名定义后可恢复效果。非法声明回滚整次重载，规则不写入 TOML。

## 服务端 SummyThreat

读取：

```js
SummyThreat.tier()
SummyThreat.globalTl()
SummyThreat.rHp()
SummyThreat.rAtk()
SummyThreat.tl(entity)
SummyThreat.kind(entity)
SummyThreat.isScaled(entity)
SummyThreat.abilities(entity)
SummyThreat.hasAbility(entity, 'pack:ability')
SummyThreat.archetype(entity)
SummyThreat.pcf(player)
SummyThreat.cdf(level, pos)
SummyThreat.playerShield(player)
SummyThreat.eximusShield(entity)
```

写入：

```js
SummyThreat.setTier('free')
SummyThreat.setGlobalTl(20)
SummyThreat.setPcf(player, 12.5)
SummyThreat.setCdf(level, pos, 8.0)
SummyThreat.setPlayerShield(player, 50)
SummyThreat.scale(entity, 20, 'normal')
SummyThreat.setAbilities(entity, ['swift', 'pack:ability'])
SummyThreat.addAbility(entity, 'pack:ability')
SummyThreat.removeAbility(entity, 'pack:ability')
SummyThreat.clearAbilities(entity)
SummyThreat.setLegendaryAction(entity, 'jade_light')
SummyThreat.setArchetype(entity, 'pack:archetype')
SummyThreat.hurtWithArmorPenetration(target, source, 100.0, 0.30)
SummyThreat.applyCorrosion(target)
SummyThreat.clearCorrosion(target)
```

自然生成时按身份分池：普通怪和卓越者抽普通 TL 能力，区域首领和 Boss 各用专用池。
`setAbilities` 显式指定普通 TL 能力，可用于已数值化的首领或 Boss；
`setLegendaryAction` 可为已数值化的普通怪指定传奇动作。显式选择随实体保存，重算 TL 不会重抽，
也不会改变实体身份。`setLegendaryAction(entity, null)` 恢复默认分配。

例如用管理员命令让一只已数值化的普通僵尸获得翠玉之光：

```mcfunction
summythreat legendary action @e[type=minecraft:zombie,sort=nearest,limit=1] set jade_light
summythreat legendary action @e[type=minecraft:zombie,sort=nearest,limit=1] reset
```

`set` 授予可在战斗中自行施放的动作，`reset` 恢复分池默认；单次效果测试仍使用 `legendary test`。

`spawn` 同时支持完整目标参数：

```js
const zombie = SummyThreat.spawn(
  event.server.overworld(),
  'minecraft:zombie',
  100, 70, 100,
  20,
  'eximus',
  20,
  ['pack:manual'],
  'pack:custom'
)
```

## 自定义能力

```js
SummyThreat.registerAbility(
  'pack:afterimage', // 必须 namespace:path
  12,                // unlockTl
  '残影',             // displayName
  0x55AAFF,          // color
  false,             // rollable，默认应为 false
  1,                 // weight
  false              // eximusOnly
)

SummyThreat.unregisterAbility('pack:afterimage')
SummyThreat.customAbilities()
```

自定义能力只注册元数据。技能行为由标准 KubeJS 事件读取实体状态后实现：

```js
EntityEvents.hurt('minecraft:zombie', event => {
  if (SummyThreat.hasAbility(event.entity, 'pack:afterimage')) {
    // 自定义行为
  }
})
```

## 自定义原型

```js
SummyThreat.registerArchetype('pack:custom', '自定义原型', 0x33CC99, false, 1)
SummyThreat.unregisterArchetype('pack:custom')
SummyThreat.customArchetypes()
```

自定义原型不会自动执行任何内置 8 原型技能。脚本应通过 `SummyThreat.archetype(entity)` 判断目标原型。

## 事件

KubeJS 事件名采用扁平形式：

```js
SummyThreatEvents.preScale(event => {
  if (SummyThreat.archetype(event.entity) === 'pack:custom') {
    event.tl = Math.min(event.tl, 12)
    // event.canceled = true 可取消整个数值化
  }
})

SummyThreatEvents.postScale(event => {
  console.info(`${event.kind} TL ${event.tl}`)
})

SummyThreatEvents.abilityChanged(event => {
  console.info(`${event.oldAbilities} -> ${event.newAbilities}`)
})

SummyThreatEvents.archetypeChanged(event => {
  console.info(`${event.oldArchetype} -> ${event.newArchetype}`)
})

SummyThreatEvents.configChanged(event => {
  console.info(`${event.source}: ${Object.keys(event.newValues)}`)
})
```

## SummyThreatConfig

`SummyThreatConfig` 仅在服务端脚本可用。

```js
SummyThreatConfig.isLoaded()
SummyThreatConfig.groups()
SummyThreatConfig.keys('generation.advanced_spawns')
SummyThreatConfig.type('generation.advanced_spawns.eximus_chance')
SummyThreatConfig.get('generation.advanced_spawns.eximus_chance')
SummyThreatConfig.defaultValue('generation.advanced_spawns.eximus_chance')
SummyThreatConfig.set('generation.advanced_spawns.eximus_chance', 0.10)
SummyThreatConfig.reset('generation.advanced_spawns.eximus_chance')
SummyThreatConfig.snapshot()
```

批量写入：

```js
const changes = {}
changes['generation.player_challenge_factor.general.resource_weight'] = 0.31
changes['defense.magic_resistance.general.hard_cap_percent'] = 85.0
SummyThreatConfig.setMany(changes)
```

注意：

- 脚本加载阶段只能读取配置默认值；写配置必须放在 `ServerEvents.loaded` 之后。
- `setMany` 先验证全部键，成功后才写入并保存。
- 配置以存档 TOML 中的真实路径为准，例如 `difficulty.global_tl`、`growth.boss.warden` 和 `skills.skill_targeting.directional_skill_hostility`。keys() 可按大组或子目录查询。
- 两代旧配置键仍可读写，旧组名也可传给 keys()；旧路径不会出现在 groups()、snapshot() 或 configChanged 事件中。setMany 同时收到同一项的多个路径时，依次采用现行路径、上一版路径、最早路径；返回值仍按传入的键索引。
- 腐蚀比例、层数与时长在 `skills.tl_abilities.corrosion`；再生比例和低恢复名单在 `skills.tl_abilities.regeneration`。旧完整键仍可读写；腐蚀规则同时用于首领破甲与公开腐蚀 API。
- 配置立即作用于之后的生成和计算，不回溯已有实体。
- `configChanged` 内再次写配置会被拒绝，防止递归。

## 重载与持久性

- 每次 server scripts 重载前清除自定义能力/原型定义，再由脚本重新注册。
- 重载失败时 ST 恢复上一份难度规则及自定义能力／原型定义；KubeJS 自己的事件监听状态由 KubeJS 管理。
- 实体 NBT 中的旧自定义 ID 会保留；定义缺失时行为暂停，重新注册同名 ID 后恢复。
- 自定义 ID 必须为小写 `namespace:path`；内置能力和原型 ID 不能覆盖。
- 自定义能力/原型默认不进入随机池，只有 `rollable=true` 才参与加权随机。
