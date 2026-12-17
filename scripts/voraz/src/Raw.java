package cristal.voraz;
public interface Raw {
    int upstreamRead(byte[] data,int offset,int size) throws java.io.IOException;
}
