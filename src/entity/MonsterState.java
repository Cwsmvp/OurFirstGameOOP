package entity;

public enum MonsterState {
    IDLE,    // Đứng yên, chờ phát hiện Player
    CHASE,   // Đuổi theo Player
    ATTACK,  // Tấn công Player
    HURT,    // Bị thương
    DEAD,    // Đã chết
    PATROL   // Đi tuần tra
}