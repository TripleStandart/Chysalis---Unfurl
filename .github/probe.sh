p() { echo "=== $1 | $2"; javap -p -cp "$CP" "$1" 2>&1 | grep -E "$2" | head -60; }
for c in net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest \
  net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext \
  net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext \
  net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext \
  net.fabricmc.fabric.api.client.gametest.v1.context.TestClientLevelContext \
  net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldBuilder; do p $c '.'; done
find ~/.gradle -name '*client-gametest*' | head
