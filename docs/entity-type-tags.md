# Boss 与结构首领实体类型标签

适用于 Summy Threat 1.20.1 Forge。掉落配置可以用以下标签做档位预设，整合包也可按需改写。

| 匹配键 | 默认成员 | 用途 |
| --- | ---: | --- |
| `#summy_threat:bosses` | 41 | 高档：ST 的原版 Boss 与默认模组 Boss 中适合按类型匹配的单位 |
| `#summy_threat:structure_leaders` | 11 | 中档：固定结构首领候选与灾变预设结构守卫 |

## 默认成员

下表的命名空间与路径以冒号拼接为完整实体 ID。

| 档位 | 命名空间 | 实体路径 |
| --- | --- | --- |
| 高 | minecraft | ender_dragon、wither、warden |
| 高 | cataclysm | netherite_monstrosity、ignis、the_harbinger、ender_guardian、the_leviathan、ancient_remnant、maledictus、scylla |
| 高 | twilightforest | naga、lich、minoshroom、hydra、ur_ghast、snow_queen、alpha_yeti |
| 高 | aether | valkyrie_queen |
| 高 | lost_aether_content | aerwhale_king |
| 高 | mowziesmobs | frostmaw、umvuthi |
| 高 | mutantmonsters | mutant_zombie、mutant_skeleton、mutant_creeper、mutant_enderman |
| 高 | irons_spellbooks | dead_king、fire_boss |
| 高 | iceandfire | hydra |
| 高 | goety | vizier、minister、hostile_redstone_monstrosity、ender_keeper |
| 高 | eeeabsmobs | nameless_guardian |
| 高 | meetyourfight | bellringer、dame_fortuna、swampjaw、rosalyne |
| 高 | bosses_of_mass_destruction | lich |
| 高 | aquamirae | captain_cornelia |
| 高 | theinkarena | ink_titan |
| 中 | minecraft | elder_guardian、piglin_brute |
| 中 | cataclysm | ender_golem、ignited_revenant、amethyst_crab、the_prowler、coralssus、kobolediator、wadjet、aptrgangr、clawdian |

## 类型匹配与实时身份

- 实体类型标签只看注册 ID。以海底神殿的远古守卫者、堡垒遗迹的猪灵蛮兵为例，固定首领另查生成来源、结构、TL10 门槛与名额；灾变九种守卫另受 TL、生成来源和缩放开关影响。仅配置中档标签会匹配这些类型的所有个体，包括普通个体。
- 暮色森林七种单体 Boss 可以作高档预设。普通刷怪笼生成的同型个体也会匹配标签，但 ST 的实时身份会将其视为普通怪；原生首领方块生成则另验来源。幻影骑士的六人组战采用整组生命预算，组员仍走普通战斗分类；单体可以是 Boss。考虑按只发奖会把一次遭遇当成六次高档击杀，默认不收幻影骑士。普通牛头人（minotaur）与米诺菇（minoshroom）是不同类型。
- 冰火传说火／冰／雷龙仅未认主的四、五阶通常进入 Boss 档，年轻野龙走普通档，驯服或认主龙保持原设；海蛇只有远古型进入 Boss 档。Goety 普通使徒与保留原设的亚玻伦共用 `goety:apostle`。钢铁守护者默认沿用原设，只在 ST 核实 FkFerrousWroughtnaut 补丁后才接入。上述类型默认不收，可按实时身份发奖，或由整合包按自己的规则加入。
- 普通敌对生物池可以动态晋升区域首领。若奖励只应给实际首领或 Boss，请读取服务端的 `SummyThreatApi.kind(LivingEntity)`，以 `leader`／`boss` 为准。玩家配置、命令强制分级或第三方脚本也不会反向修改默认类型标签。

两个标签都是独立的公开预设；它们不改变 ST 的缩放、技能、PCF 或已有的专用机制标签。模组成员均标为可选，缺少对应实体类型时会跳过。数据包可在 `data/summy_threat/tags/entity_types/` 下用同名 JSON 追加成员，或在高优先级数据包中用 `"replace": true` 替换整个名单。
