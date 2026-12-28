package telurica.core;

/** Where the energy of a work comes from. */
public interface Power {
    long stored();

    /** Pays the whole amount or nothing. */
    boolean pay(int amount);

    Power FREE = new Power() {
        @Override
        public long stored() {
            return Long.MAX_VALUE;
        }

        @Override
        public boolean pay(int amount) {
            return true;
        }
    };
}
