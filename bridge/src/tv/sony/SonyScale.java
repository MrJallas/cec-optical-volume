package tv.sony;

/** Inverse of the observed CEC truncation, fitted to the front panel of the STR-KM7000. */
final class SonyScale {
    static final int TOP=74;
    static int panel(int report) {
        if(report<0||report>255||(report&127)>100)return -1;
        return ((report&127)*TOP+99)/100;
    }
}
