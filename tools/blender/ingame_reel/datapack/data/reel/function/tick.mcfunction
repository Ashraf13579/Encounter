execute if entity @a run scoreboard players add #t reel 1
execute if score #t reel matches 1 run gamemode spectator @a
execute if score #t reel matches 1..79 run tp @a 2008 -56 2010
execute if score #t reel matches 60 run kill @e[type=encounter:boss,distance=..64,x=2000,y=-60,z=2000]
execute if score #t reel matches 300 positioned 2000.5 -60 2000.5 rotated 0 0 run encounter spawn "encounter:hollow_king"
execute if score #t reel matches 301..500 as @e[type=encounter:boss,distance=..8,x=2000.5,y=-60,z=2000.5] run attribute @s minecraft:generic.movement_speed base set 0
execute if score #t reel matches 301.. as @e[type=encounter:boss,distance=..8,x=2000.5,y=-60,z=2000.5] run tp @s 2000.5 -60 2000.5 0 0
execute if score #t reel matches 80.. run tp @a 2007.6 -56.6 2003.6 facing 2000.5 -58.6 2000.5
execute if score #t reel matches 80 run say reel camera ready
time set 6000
