p() { echo "=== $1 | $2"; javap -p -cp "$CP" "$1" 2>&1 | grep -E "$2" | head -60; }
p net.minecraft.world.level.block.ColorCollection '.'
