package local.seoultraffic;

record RoadPose(float height, float pitch) {
    private static final RoadPose NOMINAL = new RoadPose(0F, 0F);

    static RoadPose fit(float rearAxle, float frontAxle, double rearHeight, double frontHeight) {
        double base = frontAxle - rearAxle;
        if (!(base > 0) || !Double.isFinite(rearHeight) || !Double.isFinite(frontHeight)) return NOMINAL;
        double grade = (frontHeight - rearHeight) / base;
        double lift = rearHeight - rearAxle * grade;
        if (Math.abs(lift) > 0.55 || Math.abs(grade) > 0.32) return NOMINAL;
        return new RoadPose((float) lift, (float) -Math.toDegrees(Math.atan(grade)));
    }
}
