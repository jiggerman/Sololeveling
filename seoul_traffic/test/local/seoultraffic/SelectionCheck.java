package local.seoultraffic;

import java.util.UUID;

public final class SelectionCheck {
    public static void main(String[] args) {
        var fleet = new java.util.EnumMap<TrafficSelection, Integer>(TrafficSelection.class);
        for (int i = 0; i < 1000; i++) {
            var id = new UUID(0, i);
            var expected = TrafficSelection.select("SEDAN", id);
            require(expected == TrafficSelection.select("SEDAN", UUID.fromString(id.toString())));
            require(expected != TrafficSelection.TAXI && expected != TrafficSelection.BUS
                && expected != TrafficSelection.COUNTY);
            fleet.merge(expected, 1, Integer::sum);
            require(TrafficSelection.select("TAXI", id) == TrafficSelection.TAXI);
            var bus = TrafficSelection.select("BUS", id);
            require(bus == TrafficSelection.BUS || bus == TrafficSelection.COUNTY);
            fleet.merge(bus, 1, Integer::sum);
            require(TrafficSelection.select("PERSONAL", id) == null);
        }
        require(fleet.get(TrafficSelection.SONATA) > 445 && fleet.get(TrafficSelection.SONATA) < 515);
        require(fleet.get(TrafficSelection.K5) > 280 && fleet.get(TrafficSelection.K5) < 360);
        require(fleet.get(TrafficSelection.SANTA_FE) > 95 && fleet.get(TrafficSelection.SANTA_FE) < 165);
        require(fleet.get(TrafficSelection.GRANDEUR) > 45 && fleet.get(TrafficSelection.GRANDEUR) < 100);
        require(fleet.get(TrafficSelection.BUS) > 740 && fleet.get(TrafficSelection.BUS) < 820);
        require(fleet.get(TrafficSelection.COUNTY) > 180 && fleet.get(TrafficSelection.COUNTY) < 260);
        require(TrafficSelection.select("SEDAN", null) == TrafficSelection.SONATA);
        require(Math.abs(TrafficSelection.SONATA.scale(2.5F, 5F) - 0.76F) < 0.0001F);
        require(Math.abs(TrafficSelection.BUS.scale(3F, 12F) - 0.7F) < 0.0001F);
        require(RoadPose.fit(-1F, 1F, -0.35, -0.35).equals(new RoadPose(-0.35F, -0F)));
        var slope = RoadPose.fit(-1F, 1F, -0.2, 0.2);
        require(Math.abs(slope.height()) < 0.0001F && slope.pitch() < -10F);
        var ramp = RoadPose.fit(-1F, 1F, 0.05, 0.85);
        require(Math.abs(ramp.height() - 0.45F) < 0.0001F && ramp.pitch() < -20F);
        require(RoadPose.fit(-1F, 1F, Double.NaN, 0).equals(new RoadPose(0F, 0F)));
        require(RoadPose.fit(-1F, 1F, -1, 1).equals(new RoadPose(0F, 0F)));
        System.out.println("SOL04_SELECTION_AND_ROAD_POSE_PASS");
    }

    private static void require(boolean passed) {
        if (!passed) throw new AssertionError("Traffic selection invariant failed");
    }
}
