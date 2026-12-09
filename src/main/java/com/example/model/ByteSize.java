package com.example.model;

import static java.lang.Math.max;

public class ByteSize implements Comparable<ByteSize> {
     private final long bytes;
     private ByteSize(long bytes) {
         this.bytes = bytes;
     }

     @Override
     public int compareTo(ByteSize other) {
         return Long.compare(this.bytes, other.bytes);
     }

     public static ByteSize ofBytes(long bytes) {
         if(bytes < 0) {
             throw new IllegalArgumentException();
         }else{
             return new ByteSize(bytes);
         }
     }

     public long bytes() {
         return bytes;
     }


    public static ByteSize unknown() {
        return new ByteSize(-1);
    }

    public boolean isKnown() {
        return bytes >= 0;
    }

    public ByteSize add(ByteSize other){
         if(!other.isKnown() || !this.isKnown()) {
             return unknown();
         }
         return new ByteSize(this.bytes + other.bytes);
    }

    public ByteSize subtract(ByteSize other){
         if(!other.isKnown() || !this.isKnown()) {
             return unknown();
         }
         return new ByteSize(max(0, this.bytes - other.bytes));
    }

    public String formatted() {
        if (!isKnown()) {
            return "-";
        } else if (bytes < 1024L) {
            return bytes + " B";
        } else if (bytes < 1024L * 1024) {
            return Math.round(bytes / 1024.0 * 10) / 10.0 + " KB";
        } else if (bytes < 1024L * 1024 * 1024) {
            return Math.round(bytes / (1024.0 * 1024) * 10) / 10.0 + " MB";
        } else if (bytes < 1024L * 1024 * 1024 * 1024) {
            return Math.round(bytes / (1024.0 * 1024 * 1024) * 10) / 10.0 + " GB";
        } else {
            return Math.round(bytes / (1024.0 * 1024 * 1024 * 1024) * 10) / 10.0 + " TB";
        }
    }
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof ByteSize other)) return false;
        return this.bytes == other.bytes;
    }

    @Override
    public int hashCode() {
        return Long.hashCode(bytes);
    }

    @Override
    public String toString() {
        return formatted();
    }
}
