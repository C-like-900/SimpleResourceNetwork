execute if data storage srn_showcase:state repaired_tag_fixture run return 0
execute unless data storage srn_showcase:state built run return 0
execute in minecraft:overworld unless loaded 24 -55 27 run schedule function srn_showcase:repair_tag_fixture 2s replace
execute in minecraft:overworld unless loaded 24 -55 27 run return 0
execute in minecraft:overworld unless loaded 34 -55 27 run schedule function srn_showcase:repair_tag_fixture 2s replace
execute in minecraft:overworld unless loaded 34 -55 27 run return 0
execute in minecraft:overworld if block 35 -55 28 minecraft:lever run setblock 35 -55 28 minecraft:lever[face=floor,facing=north,powered=false] replace
execute in minecraft:overworld if block 34 -55 25 minecraft:dark_oak_sign run data merge block 34 -55 25 {front_text:{messages:[{text:"ЭКСПОРТ TAG",color:"white"},{text:"Любой общий тег",color:"white"},{text:"Даже дуб/камень",color:"white"},{text:"Рычаг: выкл.",color:"white"}],color:"black",has_glowing_text:1b},back_text:{messages:[{text:"ЭКСПОРТ TAG",color:"white"},{text:"Любой общий тег",color:"white"},{text:"Даже дуб/камень",color:"white"},{text:"Рычаг: выкл.",color:"white"}],color:"black",has_glowing_text:1b},is_waxed:1b}
execute in minecraft:overworld if data block 18 -55 20 Book run data modify block 18 -55 20 Book.components."minecraft:written_book_content".pages[3] set value {raw:{text:"3. Фильтры и приоритет\n\nПриоритеты: ящики 100, основная бочка 0, резерв -10.\nИмпорт сохраняет землю / уголь по фильтру. TAG совпадает по ЛЮБОМУ общему тегу: доски могут совпасть даже с брёвнами и камнем. Рычаг TAG изначально выключен."}}
execute in minecraft:overworld if data block 20 -55 20 Items[{Slot:24b,id:"minecraft:written_book"}] run data modify block 20 -55 20 Items[{Slot:24b,id:"minecraft:written_book"}].components."minecraft:written_book_content".pages[3] set value {raw:{text:"3. Фильтры и приоритет\n\nПриоритеты: ящики 100, основная бочка 0, резерв -10.\nИмпорт сохраняет землю / уголь по фильтру. TAG совпадает по ЛЮБОМУ общему тегу: доски могут совпасть даже с брёвнами и камнем. Рычаг TAG изначально выключен."}}
execute in minecraft:overworld unless block 34 -55 27 minecraft:barrel run return 0
execute in minecraft:overworld unless block 24 -55 27 minecraft:barrel run return 0
execute if data storage srn_showcase:tag_repair copied run return run function srn_showcase:repair_tag_clear
execute in minecraft:overworld unless data block 34 -55 27 Items[0] run function srn_showcase:repair_tag_finish
execute if data storage srn_showcase:state repaired_tag_fixture run return 0
execute in minecraft:overworld if data block 24 -55 27 Items[0] run tellraw @a {"text":"[SRN] Ремонт TAG остановлен: резервная бочка занята. Предметы сохранены, рычаг выключен.","color":"yellow"}
execute in minecraft:overworld if data block 24 -55 27 Items[0] run return 0
execute in minecraft:overworld run data modify storage srn_showcase:tag_repair original_items set from block 34 -55 27 Items
execute in minecraft:overworld store success score #tag_copy srn_showcase run data modify block 24 -55 27 Items set from storage srn_showcase:tag_repair original_items
execute unless score #tag_copy srn_showcase matches 1 run return 0
data modify storage srn_showcase:tag_repair copied set value 1b
function srn_showcase:repair_tag_clear
